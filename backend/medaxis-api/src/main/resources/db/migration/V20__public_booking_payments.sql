-- QR appointment payment workflow.
-- A pending payment owns a short-lived slot hold; no appointment is created
-- until the payment is verified by the backend.
CREATE TABLE public_booking_slot_holds (
    id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    department_id UUID NOT NULL REFERENCES departments(id),
    appointment_date DATE NOT NULL,
    appointment_time TIME NOT NULL,
    verification_otp_id UUID NOT NULL REFERENCES public_booking_otp(id),
    booking_payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'HELD'
        CHECK (status IN ('HELD', 'CONSUMED', 'RELEASED', 'EXPIRED')),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_public_booking_slot_holds_expiry
    ON public_booking_slot_holds(expires_at)
    WHERE status = 'HELD';

-- Prevent two active payment attempts from holding the same doctor slot.
CREATE UNIQUE INDEX uq_public_booking_active_slot_hold
    ON public_booking_slot_holds(doctor_id, appointment_date, appointment_time)
    WHERE status = 'HELD';

CREATE TABLE public_booking_payments (
    id UUID PRIMARY KEY,
    slot_hold_id UUID NOT NULL UNIQUE REFERENCES public_booking_slot_holds(id),
    gateway VARCHAR(30) NOT NULL DEFAULT 'SANDPAY_RAZORPAY',
    gateway_order_id VARCHAR(100) UNIQUE,
    gateway_payment_id VARCHAR(100) UNIQUE,
    service_id UUID NOT NULL REFERENCES service_master(id),
    service_code VARCHAR(30) NOT NULL,
    service_name VARCHAR(180) NOT NULL,
    base_amount NUMERIC(12,2) NOT NULL CHECK (base_amount >= 0),
    gst_amount NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (gst_amount = 0),
    payable_amount NUMERIC(12,2) NOT NULL CHECK (payable_amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(30) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'PENDING', 'AUTHORIZED', 'PAID', 'FAILED', 'CANCELLED', 'EXPIRED')),
    appointment_id UUID REFERENCES appointments(id),
    failure_reason TEXT,
    paid_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_public_booking_payments_status_created
    ON public_booking_payments(status, created_at DESC);

CREATE TABLE public_booking_payment_events (
    id UUID PRIMARY KEY,
    gateway_event_id VARCHAR(150),
    payment_id UUID REFERENCES public_booking_payments(id),
    event_type VARCHAR(100) NOT NULL,
    payload_hash VARCHAR(64) NOT NULL,
    signature_valid BOOLEAN NOT NULL DEFAULT FALSE,
    processed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_public_booking_payment_gateway_event
    ON public_booking_payment_events(gateway_event_id)
    WHERE gateway_event_id IS NOT NULL;
