-- PostgreSQL migration: thời hạn đăng ký và ngày kết thúc lưu trú dự kiến trên hồ sơ lưu trú.
-- Ngày kết thúc dự kiến = ngày thanh toán đăng ký (chưa có thì ngày duyệt, rồi ngày hiệu lực hồ sơ)
-- + thời hạn đăng ký (6 tháng / 1 năm). Hồ sơ chuyển phòng/trả phòng kế thừa từ lần nhận phòng gần nhất.
-- Chạy lại nhiều lần an toàn: chỉ thêm cột và điền các hồ sơ còn trống.

ALTER TABLE residency_records
    ADD COLUMN IF NOT EXISTS pricing_period VARCHAR(20),
    ADD COLUMN IF NOT EXISTS expected_end_date TIMESTAMP(6) WITH TIME ZONE;

UPDATE residency_records rr
SET pricing_period = reg.pricing_period,
    expected_end_date = COALESCE(reg.paid_at, reg.processed_at, rr.effective_date)
        + CASE reg.pricing_period WHEN 'ONE_YEAR' THEN INTERVAL '12 months' ELSE INTERVAL '6 months' END
FROM registrations reg
WHERE reg.id = rr.registration_id
  AND rr.record_type = 'NEW'
  AND rr.expected_end_date IS NULL;

UPDATE residency_records rr
SET (pricing_period, expected_end_date) = (
    SELECT n.pricing_period, n.expected_end_date
    FROM residency_records n
    WHERE n.student_id = rr.student_id
      AND n.record_type = 'NEW'
      AND n.effective_date <= rr.effective_date
    ORDER BY n.effective_date DESC
    LIMIT 1)
WHERE rr.record_type <> 'NEW'
  AND rr.expected_end_date IS NULL;

CREATE INDEX IF NOT EXISTS idx_residency_records_expected_end
    ON residency_records (expected_end_date);
