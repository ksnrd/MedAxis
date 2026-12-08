CREATE TABLE pharmacy_suppliers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    supplier_code VARCHAR(40) NOT NULL,
    name VARCHAR(180) NOT NULL,
    contact_person VARCHAR(120),
    phone VARCHAR(30),
    alternate_phone VARCHAR(30),
    email VARCHAR(160),
    gstin VARCHAR(15),
    pan_number VARCHAR(10),
    address_line1 VARCHAR(200),
    address_line2 VARCHAR(200),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(12),
    country VARCHAR(80) NOT NULL DEFAULT 'India',
    credit_days INTEGER NOT NULL DEFAULT 0 CHECK (credit_days >= 0),
    notes VARCHAR(1000),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_pharmacy_suppliers_code UNIQUE (supplier_code),
    CONSTRAINT ck_pharmacy_suppliers_gstin
        CHECK (gstin IS NULL OR gstin ~ '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$'),
    CONSTRAINT ck_pharmacy_suppliers_pan
        CHECK (pan_number IS NULL OR pan_number ~ '^[A-Z]{5}[0-9]{4}[A-Z]$')
);

CREATE UNIQUE INDEX uq_pharmacy_suppliers_gstin
    ON pharmacy_suppliers (gstin)
    WHERE gstin IS NOT NULL AND gstin <> '';

CREATE INDEX idx_pharmacy_suppliers_name_ci
    ON pharmacy_suppliers (LOWER(name));

CREATE INDEX idx_pharmacy_suppliers_phone
    ON pharmacy_suppliers (phone);
