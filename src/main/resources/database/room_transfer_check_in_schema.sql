-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds the post-room-transfer check-in fields to check_in_records
-- (CheckInRecord.checkInType / roomTransferRequestId, CheckInStatus.CANCELLED).

ALTER TABLE check_in_records
    ADD COLUMN IF NOT EXISTS check_in_type VARCHAR(20) NOT NULL DEFAULT 'REGISTRATION',
    ADD COLUMN IF NOT EXISTS room_transfer_request_id VARCHAR(40);

ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS fk_check_in_records_room_transfer_request;
ALTER TABLE check_in_records ADD CONSTRAINT fk_check_in_records_room_transfer_request
    FOREIGN KEY (room_transfer_request_id) REFERENCES room_transfer_requests (id);

-- Idempotency: 1 room transfer request has at most 1 check-in record.
CREATE UNIQUE INDEX IF NOT EXISTS uq_check_in_records_room_transfer_request
    ON check_in_records (room_transfer_request_id) WHERE room_transfer_request_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_check_in_records_student_type_status
    ON check_in_records (student_id, check_in_type, status);

-- A manually added CHECK constraint may already exist on the enum columns and would reject the new
-- values at INSERT time (surfaces as a generic 500 "Loi he thong" — DataIntegrityViolation).
ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS check_in_records_status_check;
ALTER TABLE check_in_records ADD CONSTRAINT check_in_records_status_check
    CHECK (status IN ('PENDING', 'COMPLETED', 'CANCELLED'));

ALTER TABLE check_in_records DROP CONSTRAINT IF EXISTS check_in_records_check_in_type_check;
ALTER TABLE check_in_records ADD CONSTRAINT check_in_records_check_in_type_check
    CHECK (check_in_type IN ('REGISTRATION', 'ROOM_TRANSFER'));
