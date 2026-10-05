-- Kết luận của nhân viên khi đóng sự cố IoT (Sự cố thật / Báo nhầm / Không xác định).
-- Dùng để đo độ chính xác thực tế của model AI phát hiện bất thường và để model học lại
-- từ các lần báo nhầm. Chạy trước khi deploy nếu môi trường dùng spring.jpa.hibernate.ddl-auto=validate.

ALTER TABLE iot_incidents
    ADD COLUMN IF NOT EXISTS verdict VARCHAR(20),
    ADD COLUMN IF NOT EXISTS verdict_by VARCHAR(36),
    ADD COLUMN IF NOT EXISTS verdict_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE iot_incidents DROP CONSTRAINT IF EXISTS iot_incidents_verdict_check;
ALTER TABLE iot_incidents ADD CONSTRAINT iot_incidents_verdict_check
    CHECK (verdict IS NULL OR verdict IN ('TRUE_INCIDENT', 'FALSE_ALARM', 'UNKNOWN'));

CREATE INDEX IF NOT EXISTS idx_iot_incidents_verdict_model
    ON iot_incidents (model_version, verdict, resolved_at);
