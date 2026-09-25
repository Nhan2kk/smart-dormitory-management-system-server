-- Run this migration before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- Adds asset inspection, rent refund (with proof), settlement and delayed-vacate fields to the room checkout flow
-- (RoomCheckoutRequest new columns, RoomCheckoutAssetEvaluation, refund proofs, RoomCheckoutStatus.AWAITING_SETTLEMENT).
-- room_checkout_requests.status has a manually added CHECK constraint whitelisting only the old enum values, which
-- rejects AWAITING_SETTLEMENT at INSERT/UPDATE time (surfaces as a generic 500 "Loi he thong"). Widen it below.

ALTER TABLE room_checkout_requests DROP CONSTRAINT IF EXISTS room_checkout_requests_status_check;
ALTER TABLE room_checkout_requests ADD CONSTRAINT room_checkout_requests_status_check
    CHECK (status IN ('PENDING', 'AWAITING_SETTLEMENT', 'APPROVED', 'REJECTED'));

ALTER TABLE room_checkout_requests
    ADD COLUMN IF NOT EXISTS rent_refund_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS debt_offset_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS refund_payout_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS monthly_rent_price NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS used_months NUMERIC(4, 1),
    ADD COLUMN IF NOT EXISTS remaining_months NUMERIC(4, 1),
    ADD COLUMN IF NOT EXISTS total_months INTEGER,
    ADD COLUMN IF NOT EXISTS compensation_amount NUMERIC(14, 2),
    ADD COLUMN IF NOT EXISTS asset_inspection_completed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS settlement_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS refund_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS refund_confirmed_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS refund_confirmed_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS forced_completion_note TEXT,
    ADD COLUMN IF NOT EXISTS forced_completion_by VARCHAR(100),
    ADD COLUMN IF NOT EXISTS forced_completion_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN IF NOT EXISTS vacated_at TIMESTAMP WITH TIME ZONE;

-- Requests approved BEFORE this change already released the bed at approval time: mark them as vacated so the
-- scheduler does not try to vacate them again.
UPDATE room_checkout_requests
   SET vacated_at = COALESCE(processed_at, updated_at)
 WHERE status = 'APPROVED' AND vacated_at IS NULL;

CREATE TABLE IF NOT EXISTS room_checkout_asset_evaluations (
    id VARCHAR(36) PRIMARY KEY,
    room_checkout_request_id VARCHAR(40) NOT NULL,
    asset_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL,
    issue_type VARCHAR(20),
    note TEXT,
    cost_amount NUMERIC(14, 2),
    cost_responsibility VARCHAR(20),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_room_checkout_asset_evaluation_request
        FOREIGN KEY (room_checkout_request_id) REFERENCES room_checkout_requests (id),
    CONSTRAINT fk_room_checkout_asset_evaluation_asset
        FOREIGN KEY (asset_id) REFERENCES assets (id)
);

CREATE INDEX IF NOT EXISTS idx_room_checkout_asset_evaluations_request
    ON room_checkout_asset_evaluations (room_checkout_request_id);

CREATE TABLE IF NOT EXISTS room_checkout_asset_evaluation_evidence (
    evaluation_id VARCHAR(36) NOT NULL,
    attachment_id VARCHAR(36),
    CONSTRAINT fk_room_checkout_asset_evaluation_evidence_evaluation
        FOREIGN KEY (evaluation_id) REFERENCES room_checkout_asset_evaluations (id)
);

CREATE INDEX IF NOT EXISTS idx_room_checkout_asset_evaluation_evidence_evaluation
    ON room_checkout_asset_evaluation_evidence (evaluation_id);

CREATE TABLE IF NOT EXISTS room_checkout_request_refund_proofs (
    request_id VARCHAR(40) NOT NULL,
    attachment_id VARCHAR(36),
    CONSTRAINT fk_room_checkout_refund_proofs_request
        FOREIGN KEY (request_id) REFERENCES room_checkout_requests (id)
);

CREATE INDEX IF NOT EXISTS idx_room_checkout_refund_proofs_request
    ON room_checkout_request_refund_proofs (request_id);
