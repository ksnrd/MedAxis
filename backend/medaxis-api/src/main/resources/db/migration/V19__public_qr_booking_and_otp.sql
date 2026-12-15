CREATE TABLE public_booking_config (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    public_token VARCHAR(80) NOT NULL UNIQUE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE public_booking_otp (
    id UUID PRIMARY KEY,
    mobile VARCHAR(20) NOT NULL,
    patient_mrn VARCHAR(24),
    otp_hash VARCHAR(100) NOT NULL,
    verification_token_hash VARCHAR(100),
    expires_at TIMESTAMPTZ NOT NULL,
    verified_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_public_booking_otp_mobile_created ON public_booking_otp(mobile, created_at DESC);
CREATE INDEX idx_public_booking_otp_expiry ON public_booking_otp(expires_at);
