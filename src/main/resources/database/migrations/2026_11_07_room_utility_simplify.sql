-- PostgreSQL migration: rút gọn điện nước phòng.
--   * Cấu hình lịch chỉ còn: ngày chốt, ngày thanh toán, số ngày được đóng trễ, số ngày nhắc trước hạn.
--   * Hóa đơn còn 4 trạng thái: UNPAID, OVERDUE, PAID, PAID_LATE (quá hạn = hết thời gian được đóng trễ).
--   * Bỏ ghi lỗi vi phạm, đề nghị kỷ luật, tạm ngưng dịch vụ (BQL xử lý ngoài hệ thống).
-- SchemaMigrations tự chạy file này mỗi lần khởi động, trước Hibernate. Idempotent: chạy lại an toàn.
-- Có khối DO $$ … $$ nên gửi cả file như một câu lệnh (không tách theo dấu chấm phẩy):
-- @statement-separator: EOF

BEGIN;

-- 1. Cấu hình lịch chốt ──────────────────────────────────────────────────────────────────────
ALTER TABLE room_utility_schedule
    ADD COLUMN IF NOT EXISTS due_day INTEGER,
    ADD COLUMN IF NOT EXISTS late_days INTEGER,
    ADD COLUMN IF NOT EXISTS reminder_days INTEGER;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'room_utility_schedule' AND column_name = 'payment_days') THEN
        UPDATE room_utility_schedule SET
            close_day = LEAST(close_day, 28),
            due_day = COALESCE(due_day,
                CASE
                    WHEN due_day_of_month IS NOT NULL THEN LEAST(due_day_of_month, 28)
                    WHEN LEAST(close_day, 28) + payment_days <= 28 THEN LEAST(close_day, 28) + payment_days
                    ELSE GREATEST(1, LEAST(close_day, 28) + payment_days - 30)
                END),
            late_days = COALESCE(late_days, LEAST(COALESCE(grace_period_days, 5), 15)),
            reminder_days = COALESCE(reminder_days,
                GREATEST(1, LEAST(10, CEIL(COALESCE(due_soon_warning_hours, 72) / 24.0)::INTEGER)));
    END IF;
END $$;

-- Ngày thanh toán không được trùng ngày chốt.
UPDATE room_utility_schedule SET due_day = CASE WHEN close_day >= 28 THEN 1 ELSE close_day + 1 END
WHERE due_day = close_day;

UPDATE room_utility_schedule SET due_day = 10 WHERE due_day IS NULL;
UPDATE room_utility_schedule SET late_days = 5 WHERE late_days IS NULL;
UPDATE room_utility_schedule SET reminder_days = 3 WHERE reminder_days IS NULL;

ALTER TABLE room_utility_schedule
    ALTER COLUMN close_day SET NOT NULL,
    ALTER COLUMN due_day SET NOT NULL,
    ALTER COLUMN late_days SET NOT NULL,
    ALTER COLUMN reminder_days SET NOT NULL;

ALTER TABLE room_utility_schedule
    DROP COLUMN IF EXISTS close_hour,
    DROP COLUMN IF EXISTS payment_days,
    DROP COLUMN IF EXISTS due_hour,
    DROP COLUMN IF EXISTS due_minute,
    DROP COLUMN IF EXISTS due_day_of_month,
    DROP COLUMN IF EXISTS min_payment_days,
    DROP COLUMN IF EXISTS due_soon_warning_hours,
    DROP COLUMN IF EXISTS daily_reminder_hour,
    DROP COLUMN IF EXISTS grace_period_days,
    DROP COLUMN IF EXISTS final_warning_hours_before_grace_end,
    DROP COLUMN IF EXISTS suspension_enabled,
    DROP COLUMN IF EXISTS discipline_overdue_days,
    DROP COLUMN IF EXISTS discipline_violation_count,
    DROP COLUMN IF EXISTS discipline_window_months,
    DROP COLUMN IF EXISTS warning_hours,
    DROP COLUMN IF EXISTS violation_overdue_days,
    DROP COLUMN IF EXISTS level3_overdue_days,
    DROP COLUMN IF EXISTS level3_overdue_count;

-- 2. Bỏ vi phạm và đề nghị kỷ luật ────────────────────────────────────────────────────────────
DROP TABLE IF EXISTS room_utility_violation CASCADE;
DROP TABLE IF EXISTS room_utility_discipline_proposal CASCADE;

-- 3. Hóa đơn ─────────────────────────────────────────────────────────────────────────────────
-- Quá hạn giờ tính từ lúc hết thời gian được đóng trễ (trước đây tính từ hạn thanh toán).
UPDATE room_utility_bill SET status = 'PENDING'
WHERE status = 'OVERDUE' AND COALESCE(grace_ends_at, due_at) > NOW();
UPDATE room_utility_bill SET status = 'OVERDUE'
WHERE status = 'PENDING' AND COALESCE(grace_ends_at, due_at) <= NOW();

-- Hibernate tạo CHECK theo các giá trị enum cũ: bỏ trước khi ghi giá trị mới.
ALTER TABLE room_utility_bill DROP CONSTRAINT IF EXISTS room_utility_bill_stage_check;

UPDATE room_utility_bill SET stage = CASE
    WHEN status = 'OVERDUE' THEN 'OVERDUE'
    WHEN status = 'PAID' AND paid_at > COALESCE(grace_ends_at, due_at) THEN 'PAID_LATE'
    WHEN status = 'PAID' THEN 'PAID'
    ELSE 'UNPAID'
END;

ALTER TABLE room_utility_bill
    DROP COLUMN IF EXISTS final_warning_at,
    DROP COLUMN IF EXISTS discipline_at,
    DROP COLUMN IF EXISTS daily_reminder_hour,
    DROP COLUMN IF EXISTS suspension_enabled,
    DROP COLUMN IF EXISTS service_state,
    DROP COLUMN IF EXISTS violation_target,
    DROP COLUMN IF EXISTS last_daily_reminder_on,
    DROP COLUMN IF EXISTS final_warning_notified_at,
    DROP COLUMN IF EXISTS violation_review_held_at,
    DROP COLUMN IF EXISTS violation_recorded_at,
    DROP COLUMN IF EXISTS suspension_proposed_at,
    DROP COLUMN IF EXISTS service_suspended_at,
    DROP COLUMN IF EXISTS restore_requested_at,
    DROP COLUMN IF EXISTS service_restored_at,
    DROP COLUMN IF EXISTS service_action_by,
    DROP COLUMN IF EXISTS service_note,
    DROP COLUMN IF EXISTS discipline_proposed_at;

COMMIT;
