CREATE TABLE service_master (
 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
 service_code VARCHAR(30) NOT NULL,
 service_name VARCHAR(180) NOT NULL,
 category VARCHAR(80) NOT NULL,
 department_id UUID REFERENCES departments(id),
 default_rate NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK(default_rate >= 0),
 gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK(gst_rate >= 0 AND gst_rate <= 100),
 active BOOLEAN NOT NULL DEFAULT TRUE,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT uq_service_master_code UNIQUE(service_code)
);
CREATE UNIQUE INDEX uq_service_master_name_ci ON service_master(LOWER(service_name));
ALTER TABLE op_invoice_items ADD COLUMN service_id UUID REFERENCES service_master(id);
ALTER TABLE op_invoice_items ADD COLUMN gst_rate NUMERIC(5,2) NOT NULL DEFAULT 0;
ALTER TABLE op_invoice_items ADD COLUMN tax_amount NUMERIC(12,2) NOT NULL DEFAULT 0;
ALTER TABLE op_invoice_items ADD COLUMN line_total NUMERIC(12,2);
UPDATE op_invoice_items SET line_total=line_amount WHERE line_total IS NULL;
ALTER TABLE op_invoice_items ALTER COLUMN line_total SET NOT NULL;
