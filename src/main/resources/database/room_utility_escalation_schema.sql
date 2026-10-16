-- PostgreSQL migration: cảnh báo nhiều mức, báo cáo trưởng phòng, ghi lỗi vi phạm và thu tiền mặt
-- cho hóa đơn điện nước theo phòng. Chỉ thêm cột/bảng (an toàn khi chạy lại nhiều lần).
-- Chạy trước khi deploy với spring.jpa.hibernate.ddl-auto=validate.

ALTER TABLE room_utility_schedule
    ADD COLUMN IF NOT EXISTS warning_hours INTEGER,
    ADD COLUMN IF NOT EXISTS level2_overdue_days INTEGER,
    ADD COLUMN IF NOT EXISTS violation_overdue_days INTEGER,
    ADD COLUMN IF NOT EXISTS level3_overdue_days INTEGER,
    ADD COLUMN IF NOT EXISTS level3_overdue_count INTEGER;

ALTER TABLE room_utility_bill
    ADD COLUMN IF NOT EXISTS warning_level INTEGER,
    ADD COLUMN IF NOT EXISTS level1_warned_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS level2_warned_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS violation_recorded_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS violation_target VARCHAR(20),
    ADD COLUMN IF NOT EXISTS level3_flagged_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS payment_method VARCHAR(10),
    ADD COLUMN IF NOT EXISTS cash_receipt_no VARCHAR(60),
    ADD COLUMN IF NOT EXISTS cash_proof_ids TEXT,
    ADD COLUMN IF NOT EXISTS cash_collected_by VARCHAR(36),
    ADD COLUMN IF NOT EXISTS cash_note TEXT;

CREATE TABLE IF NOT EXISTS room_utility_report (
    id VARCHAR(36) PRIMARY KEY,
    bill_id VARCHAR(36) NOT NULL,
    room_id VARCHAR(36) NOT NULL,
    reporter_id VARCHAR(36) NOT NULL,
    representative_id VARCHAR(36) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uk_room_utility_report_bill_reporter UNIQUE (bill_id, reporter_id)
);

CREATE TABLE IF NOT EXISTS room_utility_violation (
    id VARCHAR(36) PRIMARY KEY,
    bill_id VARCHAR(36) NOT NULL,
    room_id VARCHAR(36) NOT NULL,
    room_code VARCHAR(30) NOT NULL,
    student_id VARCHAR(36) NOT NULL,
    reason VARCHAR(30) NOT NULL,
    amount NUMERIC(19, 0) NOT NULL,
    overdue_days INTEGER NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT uk_room_utility_violation_bill_student UNIQUE (bill_id, student_id),
    CONSTRAINT chk_room_utility_violation_reason
        CHECK (reason IN ('ROOM_UNPAID', 'REPRESENTATIVE_COLLECTED'))
);

CREATE INDEX IF NOT EXISTS idx_room_utility_violation_student
    ON room_utility_violation (student_id);
CREATE INDEX IF NOT EXISTS idx_room_utility_report_bill
    ON room_utility_report (bill_id);
