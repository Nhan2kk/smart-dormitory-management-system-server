-- PostgreSQL migration (bản 3): quy định chậm đóng điện nước theo giai đoạn, ân hạn, nhắc nợ hằng
-- ngày, báo cáo tách trách nhiệm có BQL xét, tạm ngưng/khôi phục dịch vụ, đề nghị kỷ luật.
-- Idempotent: chạy lại nhiều lần an toàn. Chạy SAU room_utility_escalation_schema.sql.
-- Với ddl-auto=update Hibernate tự thêm cột/bảng, nhưng vẫn cần chạy file này để chép dữ liệu cũ
-- và nới CHECK constraint của lý do vi phạm.

-- 1. Cấu hình lịch chốt ──────────────────────────────────────────────────────────────────────
ALTER TABLE room_utility_schedule
    ADD COLUMN IF NOT EXISTS due_day_of_month INTEGER,
    ADD COLUMN IF NOT EXISTS due_minute INTEGER,
    ADD COLUMN IF NOT EXISTS min_payment_days INTEGER,
    ADD COLUMN IF NOT EXISTS due_soon_warning_hours INTEGER,
    ADD COLUMN IF NOT EXISTS daily_reminder_hour INTEGER,
    ADD COLUMN IF NOT EXISTS grace_period_days INTEGER,
    ADD COLUMN IF NOT EXISTS final_warning_hours_before_grace_end INTEGER,
    ADD COLUMN IF NOT EXISTS suspension_enabled BOOLEAN,
    ADD COLUMN IF NOT EXISTS discipline_overdue_days INTEGER,
    ADD COLUMN IF NOT EXISTS discipline_violation_count INTEGER,
    ADD COLUMN IF NOT EXISTS discipline_window_months INTEGER;

-- Chép ngưỡng cũ sang tên mới (phiên bản cũ giữ due_day_of_month = NULL: hạn = ngày chốt + payment_days).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'room_utility_schedule' AND column_name = 'warning_hours') THEN
        UPDATE room_utility_schedule SET
            due_soon_warning_hours = COALESCE(due_soon_warning_hours, warning_hours),
            grace_period_days = COALESCE(grace_period_days, violation_overdue_days),
            discipline_overdue_days = COALESCE(discipline_overdue_days, level3_overdue_days),
            discipline_violation_count = COALESCE(discipline_violation_count, level3_overdue_count);
    END IF;
END $$;

-- 2. Hóa đơn ─────────────────────────────────────────────────────────────────────────────────
ALTER TABLE room_utility_bill
    ADD COLUMN IF NOT EXISTS schedule_id VARCHAR(36),
    ADD COLUMN IF NOT EXISTS due_soon_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS final_warning_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS grace_ends_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS discipline_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS daily_reminder_hour INTEGER,
    ADD COLUMN IF NOT EXISTS suspension_enabled BOOLEAN,
    ADD COLUMN IF NOT EXISTS stage VARCHAR(40),
    ADD COLUMN IF NOT EXISTS service_state VARCHAR(30),
    ADD COLUMN IF NOT EXISTS due_soon_notified_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS last_daily_reminder_on DATE,
    ADD COLUMN IF NOT EXISTS final_warning_notified_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS violation_review_held_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS suspension_proposed_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS service_suspended_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS restore_requested_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS service_restored_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS service_action_by VARCHAR(36),
    ADD COLUMN IF NOT EXISTS service_note TEXT,
    ADD COLUMN IF NOT EXISTS discipline_proposed_at TIMESTAMP(6) WITH TIME ZONE;

-- Chép mốc đã xảy ra từ cột cũ (mức 1/2/3) để không gửi lại thông báo.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'room_utility_bill' AND column_name = 'level1_warned_at') THEN
        UPDATE room_utility_bill SET
            due_soon_notified_at = COALESCE(due_soon_notified_at, level1_warned_at),
            final_warning_notified_at = COALESCE(final_warning_notified_at, level2_warned_at),
            discipline_proposed_at = COALESCE(discipline_proposed_at, level3_flagged_at);
    END IF;
END $$;

UPDATE room_utility_bill SET violation_target = 'REPORTED_MEMBERS' WHERE violation_target = 'REPRESENTATIVE';
UPDATE room_utility_bill SET service_state = 'NORMAL' WHERE service_state IS NULL;

-- Giai đoạn suy ra từ các mốc (giống RoomUtilityBill#computeStage).
UPDATE room_utility_bill SET stage = CASE
    WHEN status = 'PAID' THEN 'PAID'
    WHEN discipline_proposed_at IS NOT NULL THEN 'DISCIPLINE_PROPOSED'
    WHEN violation_recorded_at IS NOT NULL THEN 'VIOLATION_RECORDED'
    WHEN violation_review_held_at IS NOT NULL THEN 'VIOLATION_PENDING_REVIEW'
    WHEN final_warning_notified_at IS NOT NULL THEN 'GRACE_FINAL_WARNING'
    WHEN overdue_notified_at IS NOT NULL OR status = 'OVERDUE' THEN 'OVERDUE_IN_GRACE'
    WHEN due_soon_notified_at IS NOT NULL THEN 'DUE_SOON'
    ELSE 'IN_TERM' END
WHERE stage IS NULL;
-- Các mốc kế hoạch (grace_ends_at, ...) của hóa đơn cũ được hệ thống tự tính bổ sung ở lần quét đầu.

-- 3. Báo cáo ─────────────────────────────────────────────────────────────────────────────────
ALTER TABLE room_utility_report
    ADD COLUMN IF NOT EXISTS accused_student_id VARCHAR(36),
    ADD COLUMN IF NOT EXISTS type VARCHAR(30),
    ADD COLUMN IF NOT EXISTS status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS reviewed_by VARCHAR(36),
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS review_note TEXT,
    ADD COLUMN IF NOT EXISTS withdrawn_at TIMESTAMP(6) WITH TIME ZONE;

UPDATE room_utility_report SET accused_student_id = representative_id WHERE accused_student_id IS NULL;
UPDATE room_utility_report SET type = 'REPRESENTATIVE_COLLECTED' WHERE type IS NULL;
-- Báo cáo cũ đã khiến hóa đơn ghi lỗi trưởng phòng coi như đã được chấp nhận; còn lại chờ BQL xét.
UPDATE room_utility_report r SET status = CASE
    WHEN EXISTS (SELECT 1 FROM room_utility_bill b
                 WHERE b.id = r.bill_id AND b.violation_target = 'REPORTED_MEMBERS') THEN 'ACCEPTED'
    ELSE 'PENDING' END
WHERE status IS NULL;

-- 4. Lỗi vi phạm ─────────────────────────────────────────────────────────────────────────────
ALTER TABLE room_utility_violation
    ADD COLUMN IF NOT EXISTS report_id VARCHAR(36),
    ADD COLUMN IF NOT EXISTS status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS revoked_by VARCHAR(36),
    ADD COLUMN IF NOT EXISTS revoked_at TIMESTAMP(6) WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS revoke_reason TEXT;

UPDATE room_utility_violation SET status = 'ACTIVE' WHERE status IS NULL;

ALTER TABLE room_utility_violation DROP CONSTRAINT IF EXISTS chk_room_utility_violation_reason;
ALTER TABLE room_utility_violation ADD CONSTRAINT chk_room_utility_violation_reason
    CHECK (reason IN ('ROOM_UNPAID', 'REPRESENTATIVE_COLLECTED', 'MEMBER_NOT_CONTRIBUTED'));

CREATE INDEX IF NOT EXISTS idx_room_utility_violation_repeat
    ON room_utility_violation (student_id, created_at);

-- 5. Đề nghị kỷ luật ─────────────────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS room_utility_discipline_proposal (
    id VARCHAR(36) PRIMARY KEY,
    bill_id VARCHAR(36) NOT NULL,
    room_id VARCHAR(36) NOT NULL,
    room_code VARCHAR(30) NOT NULL,
    student_id VARCHAR(36),
    reason VARCHAR(30) NOT NULL,
    violation_count INTEGER,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP(6) WITH TIME ZONE,
    handled_by VARCHAR(36),
    handled_at TIMESTAMP(6) WITH TIME ZONE,
    handled_note TEXT,
    CONSTRAINT uk_room_utility_discipline UNIQUE (bill_id, student_id, reason)
);

-- Hóa đơn cũ đã lên "mức 3" trước bản 3 có đề nghị kỷ luật theo phòng.
INSERT INTO room_utility_discipline_proposal (id, bill_id, room_id, room_code, student_id, reason, status, created_at)
SELECT md5(b.id || ':OVERDUE_TOO_LONG'), b.id, b.room_id, b.room_code, NULL, 'OVERDUE_TOO_LONG', 'OPEN', b.discipline_proposed_at
FROM room_utility_bill b
WHERE b.discipline_proposed_at IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM room_utility_discipline_proposal p
                  WHERE p.bill_id = b.id AND p.student_id IS NULL AND p.reason = 'OVERDUE_TOO_LONG');
