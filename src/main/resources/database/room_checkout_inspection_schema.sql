-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- New room checkout flow: pending -> inspection_scheduled -> inspected / awaiting_settlement -> approved.
-- Existing requests keep their status; preferred_inspection_date / inspection_date stay NULL for them.

ALTER TABLE room_checkout_requests DROP CONSTRAINT IF EXISTS room_checkout_requests_status_check;
ALTER TABLE room_checkout_requests ADD CONSTRAINT room_checkout_requests_status_check
    CHECK (status IN ('PENDING', 'INSPECTION_SCHEDULED', 'INSPECTED', 'AWAITING_SETTLEMENT', 'APPROVED', 'REJECTED', 'EXPIRED'));

ALTER TABLE room_checkout_requests
    ADD COLUMN IF NOT EXISTS preferred_inspection_date DATE,
    ADD COLUMN IF NOT EXISTS inspection_date DATE,
    ADD COLUMN IF NOT EXISTS inspection_scheduled_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS inspection_scheduled_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS inspection_completed_by VARCHAR(100);

-- Students who already left the dorm and still owe money are recorded as UNSETTLED.
UPDATE students
   SET dorm_financial_status = 'UNSETTLED'
 WHERE status = 'INACTIVE'
   AND dorm_financial_status <> 'UNSETTLED'
   AND user_id IN (SELECT student_id FROM bills WHERE status IN ('PENDING', 'FAILED'));
