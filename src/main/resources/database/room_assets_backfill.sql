-- Bổ sung tài sản cho các phòng chưa có tài sản đang sử dụng, để mỗi phòng có ít nhất 1 tài sản (PostgreSQL).
--   * Chỉ chèn thêm: không sửa, không xóa tài sản cũ vì biên bản nhận/trả/chuyển phòng có thể đang tham chiếu.
--   * "Chưa có" = không có tài sản ACTIVE nào; phòng chỉ còn tài sản INACTIVE (đã tháo, chờ thanh lý) cũng được bổ sung.
--   * Mỗi phòng thiếu nhận 3 tài sản theo loại sẵn có trong hệ thống: quạt trần (FAN), tủ quần áo (WARDROBE),
--     bàn học (TABLE); mã theo quy ước TS-<mã phòng>-<hậu tố>, trùng mã thì thêm số thứ tự.
--   * Chạy lại nhiều lần không tạo trùng. Toàn bộ nằm trong một transaction; còn phòng thiếu thì tự hủy hết.
--
-- Chạy tay SAU KHI sao lưu. Không đặt trong thư mục migrations/ vì prod tự chạy mọi file ở đó mỗi lần khởi động.
--   Sao lưu: pg_dump --format=custom --schema=public --file=truoc_room_assets.dump "<chuỗi kết nối>"
--   Chạy:    psql -v ON_ERROR_STOP=1 -f room_assets_backfill.sql "<chuỗi kết nối>"
--   (hoặc dán cả file vào SQL Editor của Supabase)
--
-- Xem trước, chỉ đọc: các phòng sẽ được bổ sung.
--   SELECT r.code, r.status FROM rooms r
--   WHERE NOT EXISTS (SELECT 1 FROM assets a WHERE a.room_id = r.id AND a.status = 'ACTIVE') ORDER BY r.code;

BEGIN;

-- Không cho ghi tài sản song song để hai lần chạy đồng thời không cùng chèn; vẫn đọc bình thường.
LOCK TABLE assets IN SHARE ROW EXCLUSIVE MODE;

-- Trước khi chạy
SELECT 'truoc' AS thoi_diem,
       COUNT(*) AS tong_so_phong,
       COUNT(*) FILTER (WHERE NOT EXISTS (
           SELECT 1 FROM assets a WHERE a.room_id = r.id AND a.status = 'ACTIVE')) AS phong_thieu_tai_san,
       (SELECT COUNT(*) FROM assets) AS tong_so_tai_san
FROM rooms r;

DO $room_assets$
DECLARE
    item      RECORD;
    base_code TEXT;
    new_code  TEXT;
    attempt   INT;
    added     INT := 0;
    missing   INT;
BEGIN
    FOR item IN
        SELECT r.id AS room_id, r.code AS room_code, f.id AS floor_id, f.building_id,
               t.suffix, t.name, t.type
        FROM rooms r
        JOIN floors f ON f.id = r.floor_id
        CROSS JOIN (VALUES
            (1, 'FAN',   'Quạt trần',   'FAN'),
            (2, 'WARD',  'Tủ quần áo',  'WARDROBE'),
            (3, 'TABLE', 'Bàn học',     'TABLE')
        ) AS t(ord, suffix, name, type)
        WHERE NOT EXISTS (SELECT 1 FROM assets a WHERE a.room_id = r.id AND a.status = 'ACTIVE')
        ORDER BY r.code, t.ord
    LOOP
        -- assets.code tối đa 30 ký tự; mã phòng quá dài thì cắt bớt, phần số thứ tự bên dưới tránh trùng.
        base_code := 'TS-' || LEFT(item.room_code, 17) || '-' || item.suffix;
        new_code  := base_code;
        attempt   := 1;
        WHILE EXISTS (SELECT 1 FROM assets a WHERE LOWER(a.code) = LOWER(new_code)) LOOP
            attempt  := attempt + 1;
            new_code := base_code || '-' || attempt;
        END LOOP;

        INSERT INTO assets (id, code, name, type, building_id, floor_id, room_id, condition, status,
                            in_use_date, notes, created_by, created_at, updated_by, updated_at)
        VALUES (gen_random_uuid()::text, new_code, item.name, item.type, item.building_id, item.floor_id, item.room_id,
                'GOOD', 'ACTIVE', CURRENT_DATE, 'Bổ sung cho phòng chưa có tài sản', 'system', NOW(), 'system', NOW());
        added := added + 1;
    END LOOP;

    SELECT COUNT(*) INTO missing
    FROM rooms r
    WHERE NOT EXISTS (SELECT 1 FROM assets a WHERE a.room_id = r.id AND a.status = 'ACTIVE');
    IF missing > 0 THEN
        RAISE EXCEPTION 'Còn % phòng chưa có tài sản, hủy toàn bộ thay đổi', missing;
    END IF;
    RAISE NOTICE 'Đã thêm % tài sản, không còn phòng nào thiếu tài sản', added;
END
$room_assets$;

COMMIT;

-- Sau khi chạy: phong_thieu_tai_san phải bằng 0
SELECT 'sau' AS thoi_diem,
       COUNT(*) AS tong_so_phong,
       COUNT(*) FILTER (WHERE NOT EXISTS (
           SELECT 1 FROM assets a WHERE a.room_id = r.id AND a.status = 'ACTIVE')) AS phong_thieu_tai_san,
       (SELECT COUNT(*) FROM assets) AS tong_so_tai_san
FROM rooms r;
