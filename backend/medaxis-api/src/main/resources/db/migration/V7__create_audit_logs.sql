CREATE TABLE audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id VARCHAR(100),
    user_email VARCHAR(254),
    session_id VARCHAR(100),
    event_type VARCHAR(20) NOT NULL,
    module VARCHAR(120),
    action VARCHAR(500),
    details TEXT,
    ip_address VARCHAR(64),
    user_agent TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_audit_logs_event_type CHECK (event_type IN ('LOGIN', 'LOGOUT', 'PAGE_VIEW', 'ACTION'))
);

CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_user_email ON audit_logs (LOWER(user_email));
CREATE INDEX idx_audit_logs_event_type ON audit_logs (event_type);
