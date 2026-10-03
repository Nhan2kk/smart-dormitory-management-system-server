-- PostgreSQL migration for dormitory-wide utility prices.
-- Run once before deploying with spring.jpa.hibernate.ddl-auto=validate.
-- The development profile currently uses ddl-auto=update; this script also adds
-- database constraints that Hibernate's automatic table creation does not add.

CREATE TABLE IF NOT EXISTS utility_tariff_version (
    id VARCHAR(36) PRIMARY KEY,
    commodity VARCHAR(20) NOT NULL,
    pricing_mode VARCHAR(30) NOT NULL,
    effective_from DATE NOT NULL,
    effective_to DATE,
    status VARCHAR(20) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_by VARCHAR(100),
    activated_by VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    activated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_utility_tariff_commodity CHECK (commodity IN ('ELECTRICITY', 'WATER')),
    CONSTRAINT chk_utility_tariff_mode CHECK (pricing_mode IN ('PROGRESSIVE', 'FLAT_PER_UNIT')),
    CONSTRAINT chk_utility_tariff_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'ACTIVE', 'SUPERSEDED')),
    CONSTRAINT chk_utility_tariff_dates CHECK (effective_to IS NULL OR effective_to > effective_from)
);

CREATE TABLE IF NOT EXISTS utility_tariff_tier (
    id VARCHAR(36) PRIMARY KEY,
    tariff_id VARCHAR(36) NOT NULL REFERENCES utility_tariff_version(id) ON DELETE CASCADE,
    ordinal INTEGER NOT NULL,
    lower_inclusive NUMERIC(16,4) NOT NULL,
    upper_exclusive NUMERIC(16,4),
    unit_price NUMERIC(16,4) NOT NULL,
    CONSTRAINT uk_utility_tariff_tier_ordinal UNIQUE (tariff_id, ordinal),
    CONSTRAINT chk_utility_tariff_tier_bounds CHECK (lower_inclusive >= 0 AND (upper_exclusive IS NULL OR upper_exclusive > lower_inclusive)),
    CONSTRAINT chk_utility_tariff_tier_price CHECK (unit_price >= 0)
);

CREATE INDEX IF NOT EXISTS idx_utility_tariff_lookup
    ON utility_tariff_version (commodity, effective_from, status);

CREATE UNIQUE INDEX IF NOT EXISTS uk_utility_tariff_commodity_start
    ON utility_tariff_version (commodity, effective_from)
    WHERE status IN ('ACTIVE', 'SCHEDULED');
