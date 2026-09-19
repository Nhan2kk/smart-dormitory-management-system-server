-- Run once before deploying with JPA_DDL_AUTO=validate.
-- JPA_DDL_AUTO=update creates the same table automatically.

CREATE TABLE IF NOT EXISTS password_reset_requests (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    destination_hash VARCHAR(64) NOT NULL,
    channel VARCHAR(16) NOT NULL DEFAULT 'EMAIL',
    otp_hash VARCHAR(64) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_password_reset_user_created
    ON password_reset_requests (user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_password_reset_expires_at
    ON password_reset_requests (expires_at);
