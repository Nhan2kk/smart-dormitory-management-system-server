-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds the student's price-difference acknowledgement to room_transfer_requests.

ALTER TABLE room_transfer_requests
    ADD COLUMN IF NOT EXISTS price_difference_acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS price_difference_acknowledged_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS acknowledged_price_difference NUMERIC(14, 2);

-- Requests submitted before this change had no acknowledgement step: treat the still-pending ones as acknowledged so
-- the approval check does not block them.
UPDATE room_transfer_requests
   SET price_difference_acknowledged = TRUE
 WHERE status = 'PENDING' AND price_difference_acknowledged = FALSE;
