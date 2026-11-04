-- Giá Tòa → Tầng → Phòng theo quy tắc "giá cập nhật sau cùng thắng".
-- Mỗi cấp lưu thời điểm giá đổi lần cuối (price_updated_at, khác updated_at vì updated_at đổi cả khi sửa tên hay trạng thái),
-- tầng/phòng lưu thêm nguồn của giá đang áp dụng (price_source: BUILDING | FLOOR | ROOM) và luôn có sẵn giá đang áp dụng.
-- Chạy được nhiều lần (PostgreSQL, SchemaMigrations tự chạy khi khởi động): chỉ điền các dòng chưa có nguồn giá.

ALTER TABLE buildings ADD COLUMN IF NOT EXISTS price_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE floors ADD COLUMN IF NOT EXISTS price_source VARCHAR(20);
ALTER TABLE floors ADD COLUMN IF NOT EXISTS price_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS price_source VARCHAR(20);
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS price_updated_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE floors DROP CONSTRAINT IF EXISTS floors_price_source_check;
ALTER TABLE floors
    ADD CONSTRAINT floors_price_source_check CHECK (price_source IS NULL OR price_source IN ('BUILDING', 'FLOOR'));
ALTER TABLE rooms DROP CONSTRAINT IF EXISTS rooms_price_source_check;
ALTER TABLE rooms
    ADD CONSTRAINT rooms_price_source_check
        CHECK (price_source IS NULL OR price_source IN ('BUILDING', 'FLOOR', 'ROOM'));

UPDATE buildings SET price_updated_at = updated_at WHERE price_updated_at IS NULL;

-- Tầng chưa có giá hoặc bằng giá tòa → theo tòa; khác → giá riêng của tầng.
UPDATE floors f
SET price_source = CASE
        WHEN f.base_room_price IS NULL OR f.base_room_price = b.base_room_price THEN 'BUILDING'
        ELSE 'FLOOR'
    END,
    base_room_price = COALESCE(f.base_room_price, b.base_room_price),
    price_updated_at = COALESCE(f.price_updated_at, f.updated_at)
FROM buildings b
WHERE b.id = f.building_id
  AND f.price_source IS NULL;

-- Phòng chưa có giá hoặc bằng giá tầng → theo nguồn của tầng; khác → giá riêng của phòng.
UPDATE rooms r
SET price_source = CASE
        WHEN r.price IS NULL OR r.price = f.base_room_price THEN f.price_source
        ELSE 'ROOM'
    END,
    price = COALESCE(r.price, f.base_room_price),
    price_updated_at = COALESCE(r.price_updated_at, r.updated_at)
FROM floors f
WHERE f.id = r.floor_id
  AND r.price_source IS NULL;
