ALTER TABLE audit_logs
    ADD COLUMN legacy_id BIGINT;

CREATE UNIQUE INDEX uq_audit_logs_legacy_id
    ON audit_logs (legacy_id)
    WHERE legacy_id IS NOT NULL;
