-- Chỉ số công tơ lúc nhận phòng lưu số lẻ (kWh, m³ cộng dồn của phòng) thay cho số nguyên.
-- Hibernate ddl-auto=update không tự đổi kiểu cột đã có nên cần chạy tay. Chạy được nhiều lần.
ALTER TABLE check_in_records ALTER COLUMN initial_electricity TYPE NUMERIC(12, 3);
ALTER TABLE check_in_records ALTER COLUMN initial_water TYPE NUMERIC(12, 3);
