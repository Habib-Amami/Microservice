ALTER TABLE settlements
    ADD COLUMN idempotency_key VARCHAR(128) NULL,
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN reversed_at DATETIME(6) NULL,
    ADD COLUMN reversal_reason VARCHAR(255) NULL;

CREATE UNIQUE INDEX ux_settlement_idempotency_key ON settlements (idempotency_key);
CREATE INDEX ix_settlement_status ON settlements (status);
