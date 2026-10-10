-- Apply before deployment when Hibernate ddl-auto=validate.
ALTER TABLE registrations ADD COLUMN IF NOT EXISTS paid_at timestamptz;
CREATE TABLE IF NOT EXISTS registration_payment_attempts (
    id varchar(40) PRIMARY KEY,
    registration_id varchar(40) NOT NULL REFERENCES registrations(id),
    payment_code varchar(20) NOT NULL UNIQUE,
    amount_vnd bigint NOT NULL,
    status varchar(20) NOT NULL,
    qr_expires_at timestamptz NOT NULL,
    paid_at timestamptz,
    sepay_transaction_id bigint,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_payment_attempt_registration ON registration_payment_attempts(registration_id);

CREATE TABLE IF NOT EXISTS sepay_transactions (
    id bigint PRIMARY KEY,
    gateway varchar(255),
    account_number varchar(255),
    sub_account varchar(255),
    code varchar(255),
    content text,
    reference_code varchar(255),
    description text,
    transfer_type varchar(5),
    transfer_amount bigint,
    transaction_date timestamptz,
    raw_payload text NOT NULL,
    processing_status varchar(30) NOT NULL,
    review_reason varchar(50),
    attempt_id varchar(40),
    registration_id varchar(40),
    received_at timestamptz NOT NULL,
    resolved_by varchar(255),
    resolved_at timestamptz,
    resolution_note text
);
CREATE INDEX IF NOT EXISTS idx_sepay_transactions_status ON sepay_transactions(processing_status);
