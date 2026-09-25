-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds the refund-proof attachments of a room transfer request
-- (RoomTransferRequest.refundProofAttachmentIds — element collection, same convention as
-- room_transfer_request_attachments: no FK to the attachments table).

CREATE TABLE IF NOT EXISTS room_transfer_request_refund_proofs (
    request_id VARCHAR(40) NOT NULL,
    attachment_id VARCHAR(36),
    CONSTRAINT fk_room_transfer_refund_proofs_request
        FOREIGN KEY (request_id) REFERENCES room_transfer_requests (id)
);

CREATE INDEX IF NOT EXISTS idx_room_transfer_refund_proofs_request
    ON room_transfer_request_refund_proofs (request_id);
