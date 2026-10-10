-- Đồng bộ lại vị trí & thời gian lưu trú trong hồ sơ sinh viên (bảng students) cho dữ liệu cũ.
-- Từ bản BE này, các cột được ghi tự động:
--   * Đăng ký được duyệt  → building/floor/room_number/bed_number, start_date = ngày bắt đầu tính tiền
--                           (check_in_records.stay_start_date), end_date = NULL
--   * Chuyển phòng xong   → đổi building/floor/room_number/bed_number, giữ start_date
--   * Trả phòng xong      → xoá vị trí, status = INACTIVE, end_date = ngày trả phòng
-- Script chỉ cần chạy 1 lần (PostgreSQL). Chạy nhiều lần vẫn an toàn.

BEGIN;

-- 1. Sinh viên đang giữ giường (đang ở / đã duyệt chờ nhận phòng): ghi đủ vị trí hiện tại theo giường,
--    trạng thái ACTIVE và xoá ngày kết thúc cũ (của lần ở trước).
UPDATE students s
SET building    = b.name,
    floor       = COALESCE(SUBSTRING(f.symbol FROM '[0-9]+'), SUBSTRING(f.name FROM '[0-9]+'))::int,
    room_number = r.code,
    bed_number  = bd.code,
    status      = 'ACTIVE',
    end_date    = NULL
FROM beds bd
JOIN rooms r      ON r.id = bd.room_id
JOIN floors f     ON f.id = r.floor_id
JOIN buildings b  ON b.id = r.building_id
WHERE bd.student_id = s.user_id
  AND bd.status = 'OCCUPIED';

-- 2. Ngày bắt đầu lưu trú = ngày bắt đầu tính tiền của biên bản nhận phòng thuộc đăng ký đang hiệu lực (APPROVED).
UPDATE students s
SET start_date = c.stay_start_date
FROM (
    SELECT DISTINCT ON (ci.student_id) ci.student_id, ci.stay_start_date
    FROM check_in_records ci
    JOIN registrations reg ON reg.id = ci.registration_id
    WHERE ci.check_in_type = 'REGISTRATION'
      AND ci.status <> 'CANCELLED'
      AND reg.status = 'APPROVED'
    ORDER BY ci.student_id, ci.created_at DESC
) c
WHERE c.student_id = s.user_id
  AND EXISTS (SELECT 1 FROM beds bd WHERE bd.student_id = s.user_id AND bd.status = 'OCCUPIED');

-- 3. Sinh viên đã trả phòng (không còn giường): xoá vị trí còn sót lại, giữ start_date/end_date làm lịch sử.
UPDATE students s
SET building = NULL,
    floor = NULL,
    room_number = NULL,
    bed_number = NULL
WHERE s.status = 'INACTIVE'
  AND NOT EXISTS (SELECT 1 FROM beds bd WHERE bd.student_id = s.user_id AND bd.status IN ('OCCUPIED', 'RESERVED'));

-- Kiểm tra: sinh viên đang có giường mà vẫn thiếu ngày bắt đầu (không tìm được biên bản nhận phòng) → bổ sung tay.
SELECT s.student_code, s.room_number, s.bed_number, s.start_date, s.end_date
FROM students s
WHERE EXISTS (SELECT 1 FROM beds bd WHERE bd.student_id = s.user_id AND bd.status = 'OCCUPIED')
  AND s.start_date IS NULL;

COMMIT;  -- kết quả không đúng thì đổi thành ROLLBACK;
