-- Thanh toán hoá đơn phát sinh bằng QR SePay. Chạy trước khi deploy khi Hibernate ddl-auto=validate
-- (sau sepay_registration_schema.sql). Các câu lệnh chạy lại nhiều lần vẫn an toàn.
CREATE TABLE IF NOT EXISTS bill_payment_attempts (
    id varchar(40) PRIMARY KEY,
    bill_id varchar(40) NOT NULL REFERENCES bills(id),
    payment_code varchar(20) NOT NULL UNIQUE,
    amount_vnd bigint NOT NULL,
    status varchar(20) NOT NULL,
    qr_expires_at timestamptz NOT NULL,
    paid_at timestamptz,
    sepay_transaction_id bigint,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bill_payment_attempt_bill ON bill_payment_attempts(bill_id);

ALTER TABLE sepay_transactions ADD COLUMN IF NOT EXISTS bill_id varchar(40);
