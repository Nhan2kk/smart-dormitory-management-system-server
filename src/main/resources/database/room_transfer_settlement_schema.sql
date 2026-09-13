-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds the asset-inspection + settlement fields for the room transfer flow
-- (RoomTransferAssetEvaluation entity + new columns on room_transfer_requests).
-- Bill.bill_type/source_type columns are VARCHAR(30)/VARCHAR(40) already wide enough for the new
-- enum values ROOM_TRANSFER_SETTLEMENT / ROOM_TRANSFER_REQUEST, and room_transfer_requests.status
-- is VARCHAR(20) — AWAITING_SETTLEMENT (19 chars) fits — but all 3 columns also have a manually
-- added CHECK constraint whitelisting only the old enum values, which rejects the new ones at
-- INSERT time (surfaces as a generic 500 "Loi he thong" since it's a DataIntegrityViolation, not
-- an ApiException). Widen those constraints below.

ALTER TABLE bills DROP CONSTRAINT IF EXISTS bills_bill_type_check;
ALTER TABLE bills ADD CONSTRAINT bills_bill_type_check
    CHECK (bill_type IN ('MAINTENANCE_COST', 'CHECKOUT_SETTLEMENT', 'ROOM_TRANSFER_SETTLEMENT'));

ALTER TABLE bills DROP CONSTRAINT IF EXISTS bills_source_type_check;
ALTER TABLE bills ADD CONSTRAINT bills_source_type_check
    CHECK (source_type IN ('SUPPORT_MAINTENANCE_REQUEST', 'ROOM_CHECKOUT_REQUEST', 'ROOM_TRANSFER_REQUEST'));

ALTER TABLE room_transfer_requests DROP CONSTRAINT IF EXISTS room_transfer_requests_status_check;
ALTER TABLE room_transfer_requests ADD CONSTRAINT room_transfer_requests_status_check
    CHECK (status IN ('PENDING', 'AWAITING_SETTLEMENT', 'APPROVED', 'REJECTED', 'EXPIRED'));

ALTER TABLE room_transfer_requests
    ADD COLUMN IF NOT EXISTS asset_inspection_completed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS price_difference_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS compensation_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS settlement_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS settlement_due_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS settled_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS expired_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS forced_completion_note TEXT,
    ADD COLUMN IF NOT EXISTS forced_completion_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS forced_completion_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS refund_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS refund_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS refund_confirmed_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS refund_confirmed_at TIMESTAMP WITH TIME ZONE;

CREATE TABLE IF NOT EXISTS room_transfer_asset_evaluations (
    id VARCHAR(36) PRIMARY KEY,
    room_transfer_request_id VARCHAR(40) NOT NULL,
    asset_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL,
    issue_type VARCHAR(20),
    note TEXT,
    cost_amount NUMERIC(14, 2),
    cost_responsibility VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_room_transfer_asset_evaluation_request
        FOREIGN KEY (room_transfer_request_id) REFERENCES room_transfer_requests (id),
    CONSTRAINT fk_room_transfer_asset_evaluation_asset
        FOREIGN KEY (asset_id) REFERENCES assets (id)
);

CREATE INDEX IF NOT EXISTS idx_room_transfer_asset_evaluations_request
    ON room_transfer_asset_evaluations (room_transfer_request_id);

CREATE TABLE IF NOT EXISTS room_transfer_asset_evaluation_evidence (
    evaluation_id VARCHAR(36) NOT NULL,
    attachment_id VARCHAR(36),
    CONSTRAINT fk_room_transfer_asset_evaluation_evidence_evaluation
        FOREIGN KEY (evaluation_id) REFERENCES room_transfer_asset_evaluations (id)
);

CREATE INDEX IF NOT EXISTS idx_room_transfer_asset_evaluation_evidence_evaluation
    ON room_transfer_asset_evaluation_evidence (evaluation_id);
