-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds students.dorm_financial_status (CLEARED | UNSETTLED) and RegistrationStatus.COMPLETED.

ALTER TABLE students
    ADD COLUMN IF NOT EXISTS dorm_financial_status VARCHAR(30) NOT NULL DEFAULT 'CLEARED';

-- Hibernate may have generated a CHECK constraint on registrations.status that rejects the new COMPLETED value.
ALTER TABLE registrations DROP CONSTRAINT IF EXISTS registrations_status_check;
ALTER TABLE registrations ADD CONSTRAINT registrations_status_check
    CHECK (status IN ('PENDING_PAYMENT', 'PAID', 'APPROVED', 'REJECTED', 'CANCELLED', 'EXPIRED', 'COMPLETED'));

-- Students who already left the dorm still hold an APPROVED registration that blocks re-registering.
UPDATE registrations
   SET status = 'COMPLETED'
 WHERE status = 'APPROVED'
   AND student_id IN (SELECT user_id FROM students WHERE status = 'INACTIVE');

-- Students who already left the dorm and still owe money are recorded as UNSETTLED.
UPDATE students
   SET dorm_financial_status = 'UNSETTLED'
 WHERE status = 'INACTIVE'
   AND user_id IN (SELECT student_id FROM bills WHERE status IN ('PENDING', 'FAILED'));
