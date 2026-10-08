-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- New room transfer flow (old-room asset inspection, like room checkout):
--   pending -> inspection_scheduled (BQL chốt ngày kiểm tra) -> inspected (BQL kiểm tra tài sản phòng cũ)
--   -> approved / awaiting_settlement.
-- Existing requests keep their status; preferred_inspection_date / inspection_date stay NULL for them. Requests still
-- PENDING must go through accept -> inspection before they can be approved.

ALTER TABLE room_transfer_requests DROP CONSTRAINT IF EXISTS room_transfer_requests_status_check;
ALTER TABLE room_transfer_requests ADD CONSTRAINT room_transfer_requests_status_check
    CHECK (status IN ('PENDING', 'INSPECTION_SCHEDULED', 'INSPECTED', 'AWAITING_SETTLEMENT', 'APPROVED', 'REJECTED', 'EXPIRED'));

ALTER TABLE room_transfer_requests
    ADD COLUMN IF NOT EXISTS preferred_inspection_date DATE,
    ADD COLUMN IF NOT EXISTS inspection_date DATE,
    ADD COLUMN IF NOT EXISTS inspection_scheduled_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS inspection_scheduled_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS inspection_completed_by VARCHAR(100);
