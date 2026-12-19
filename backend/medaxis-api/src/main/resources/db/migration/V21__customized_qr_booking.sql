-- Dedicated customized QR booking configuration and optional UPI reference.
ALTER TABLE patients ALTER COLUMN date_of_birth DROP NOT NULL;
ALTER TABLE patients ALTER COLUMN address DROP NOT NULL;

CREATE TABLE customized_qr_booking_config (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    public_token VARCHAR(80) NOT NULL UNIQUE,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO customized_qr_booking_config(id, public_token, enabled)
VALUES (1, replace(gen_random_uuid()::text, '-', ''), TRUE);

CREATE TABLE customized_qr_booking_payment_reference (
    id UUID PRIMARY KEY,
    appointment_id UUID NOT NULL UNIQUE REFERENCES appointments(id),
    utr VARCHAR(100),
    payment_method VARCHAR(30) NOT NULL DEFAULT 'UPI_QR',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
