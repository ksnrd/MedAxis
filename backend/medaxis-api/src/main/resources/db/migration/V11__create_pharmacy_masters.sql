CREATE TABLE pharmacy_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_pharmacy_categories_name_ci
    ON pharmacy_categories (LOWER(name));

CREATE TABLE pharmacy_manufacturers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(160) NOT NULL,
    contact_person VARCHAR(120),
    phone VARCHAR(30),
    email VARCHAR(160),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_pharmacy_manufacturers_name_ci
    ON pharmacy_manufacturers (LOWER(name));

CREATE TABLE pharmacy_units (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(60) NOT NULL,
    abbreviation VARCHAR(20) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uq_pharmacy_units_name_ci ON pharmacy_units (LOWER(name));
CREATE UNIQUE INDEX uq_pharmacy_units_abbreviation_ci ON pharmacy_units (LOWER(abbreviation));

CREATE TABLE pharmacy_medicines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    medicine_code VARCHAR(40) NOT NULL,
    name VARCHAR(180) NOT NULL,
    generic_name VARCHAR(180),
    brand_name VARCHAR(180),
    strength VARCHAR(80),
    dosage_form VARCHAR(60),
    category_id UUID REFERENCES pharmacy_categories(id),
    manufacturer_id UUID REFERENCES pharmacy_manufacturers(id),
    unit_id UUID REFERENCES pharmacy_units(id),
    barcode VARCHAR(80),
    hsn_code VARCHAR(20),
    gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (gst_rate >= 0 AND gst_rate <= 100),
    reorder_level NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (reorder_level >= 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_pharmacy_medicines_code UNIQUE (medicine_code)
);

CREATE UNIQUE INDEX uq_pharmacy_medicines_barcode
    ON pharmacy_medicines (barcode) WHERE barcode IS NOT NULL AND barcode <> '';

CREATE INDEX idx_pharmacy_medicines_name_ci
    ON pharmacy_medicines (LOWER(name));

CREATE INDEX idx_pharmacy_medicines_category
    ON pharmacy_medicines (category_id);

INSERT INTO pharmacy_units (name, abbreviation) VALUES
    ('Tablet', 'TAB'),
    ('Capsule', 'CAP'),
    ('Bottle', 'BTL'),
    ('Strip', 'STRIP'),
    ('Tube', 'TUBE'),
    ('Vial', 'VIAL'),
    ('Ampoule', 'AMP'),
    ('Piece', 'PCS');
