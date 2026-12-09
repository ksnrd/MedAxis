CREATE SEQUENCE op_invoice_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE op_invoices (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    patient_id UUID NOT NULL REFERENCES patients(id),
    invoice_date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(20) NOT NULL DEFAULT 'Draft' CHECK (status IN ('Draft','Approved','Cancelled')),
    payor_name VARCHAR(180),
    remarks TEXT,
    discount_type VARCHAR(12) NOT NULL DEFAULT 'PERCENT' CHECK (discount_type IN ('PERCENT','AMOUNT')),
    discount_value NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (discount_value >= 0),
    discount_reason VARCHAR(250),
    authorized_by VARCHAR(150),
    gross_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    discount_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    net_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    collected_amount NUMERIC(12,2) NOT NULL DEFAULT 0,
    created_by VARCHAR(254),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    approved_at TIMESTAMPTZ
);

CREATE TABLE op_invoice_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES op_invoices(id) ON DELETE CASCADE,
    description VARCHAR(250) NOT NULL,
    quantity NUMERIC(10,2) NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(12,2) NOT NULL CHECK (unit_price >= 0),
    line_amount NUMERIC(12,2) NOT NULL CHECK (line_amount >= 0)
);

CREATE TABLE op_invoice_payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id UUID NOT NULL REFERENCES op_invoices(id),
    payment_mode VARCHAR(30) NOT NULL,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    reference_number VARCHAR(120),
    received_by VARCHAR(254),
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_op_invoices_patient_date ON op_invoices(patient_id, invoice_date DESC);
CREATE INDEX idx_op_invoice_items_invoice ON op_invoice_items(invoice_id);
CREATE INDEX idx_op_invoice_payments_invoice ON op_invoice_payments(invoice_id);
