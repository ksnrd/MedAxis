CREATE TABLE pharmacy_stock_batches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    medicine_id UUID NOT NULL REFERENCES pharmacy_medicines(id),
    batch_number VARCHAR(80) NOT NULL,
    expiry_date DATE NOT NULL,
    quantity_available NUMERIC(14,3) NOT NULL CHECK (quantity_available >= 0),
    purchase_rate NUMERIC(14,2) NOT NULL DEFAULT 0 CHECK (purchase_rate >= 0),
    selling_rate NUMERIC(14,2) NOT NULL CHECK (selling_rate >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_pharmacy_batch UNIQUE (medicine_id, batch_number)
);
CREATE INDEX idx_pharmacy_stock_fefo ON pharmacy_stock_batches(medicine_id, expiry_date)
    WHERE quantity_available > 0;

CREATE TABLE pharmacy_dispenses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    patient_id UUID NOT NULL REFERENCES patients(id),
    dispensed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    subtotal NUMERIC(14,2) NOT NULL,
    tax_amount NUMERIC(14,2) NOT NULL,
    total_amount NUMERIC(14,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DISPENSED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE SEQUENCE pharmacy_invoice_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE pharmacy_dispense_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    dispense_id UUID NOT NULL REFERENCES pharmacy_dispenses(id),
    medicine_id UUID NOT NULL REFERENCES pharmacy_medicines(id),
    batch_id UUID NOT NULL REFERENCES pharmacy_stock_batches(id),
    quantity NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    unit_rate NUMERIC(14,2) NOT NULL,
    gst_rate NUMERIC(5,2) NOT NULL,
    tax_amount NUMERIC(14,2) NOT NULL,
    line_total NUMERIC(14,2) NOT NULL
);
CREATE TABLE pharmacy_stock_transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    batch_id UUID NOT NULL REFERENCES pharmacy_stock_batches(id),
    transaction_type VARCHAR(30) NOT NULL,
    quantity_change NUMERIC(14,3) NOT NULL,
    reference_id UUID,
    remarks VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO pharmacy_categories(name, description)
VALUES ('General Medicine', 'Sample medicines for pharmacy dispensing')
ON CONFLICT DO NOTHING;

INSERT INTO pharmacy_manufacturers(name)
VALUES ('MedAxis Sample Pharma')
ON CONFLICT DO NOTHING;

INSERT INTO pharmacy_medicines(
 medicine_code,name,generic_name,brand_name,strength,dosage_form,
 category_id,manufacturer_id,unit_id,gst_rate,reorder_level
)
SELECT v.code,v.name,v.generic,v.brand,v.strength,v.form,c.id,m.id,u.id,v.gst,10
FROM (VALUES
 ('MED-S001','Paracetamol','Paracetamol','Samplemol','500 mg','Tablet',5.00,'TAB'),
 ('MED-S002','Cetirizine','Cetirizine','AllerSample','10 mg','Tablet',5.00,'TAB'),
 ('MED-S003','Amoxicillin','Amoxicillin','AmoxiSample','500 mg','Capsule',5.00,'CAP'),
 ('MED-S004','ORS Powder','Oral Rehydration Salts','HydraSample','21.8 g','Sachet',5.00,'PCS'),
 ('MED-S005','Omeprazole','Omeprazole','GastroSample','20 mg','Capsule',5.00,'CAP'),
 ('MED-S006','Vitamin C','Ascorbic Acid','CeeSample','500 mg','Tablet',5.00,'TAB'),
 ('MED-S007','Antacid Suspension','Aluminium Hydroxide + Magnesium Hydroxide','AcidSample','170 ml','Suspension',5.00,'BTL'),
 ('MED-S008','Povidone-Iodine','Povidone-Iodine','WoundSample','10%','Solution',5.00,'BTL')
) AS v(code,name,generic,brand,strength,form,gst,unit_code)
JOIN pharmacy_categories c ON LOWER(c.name)='general medicine'
JOIN pharmacy_manufacturers m ON LOWER(m.name)='medaxis sample pharma'
JOIN pharmacy_units u ON u.abbreviation=v.unit_code
ON CONFLICT (medicine_code) DO NOTHING;

INSERT INTO pharmacy_stock_batches(medicine_id,batch_number,expiry_date,quantity_available,purchase_rate,selling_rate)
SELECT id, 'SAMPLE-' || medicine_code, CURRENT_DATE + INTERVAL '18 months', 100, price*0.65, price
FROM (
 SELECT id, medicine_code,
 CASE medicine_code
  WHEN 'MED-S001' THEN 2.00 WHEN 'MED-S002' THEN 1.50
  WHEN 'MED-S003' THEN 8.00 WHEN 'MED-S004' THEN 18.00
  WHEN 'MED-S005' THEN 3.50 WHEN 'MED-S006' THEN 2.50
  WHEN 'MED-S007' THEN 65.00 WHEN 'MED-S008' THEN 45.00
 END AS price
 FROM pharmacy_medicines WHERE medicine_code IN
 ('MED-S001','MED-S002','MED-S003','MED-S004','MED-S005','MED-S006','MED-S007','MED-S008')
) x
WHERE NOT EXISTS (SELECT 1 FROM pharmacy_stock_batches b WHERE b.medicine_id=x.id AND b.batch_number='SAMPLE-'||x.medicine_code);
