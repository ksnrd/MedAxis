CREATE TABLE patient_identity_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id UUID NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
    identity_type VARCHAR(40) NOT NULL,
    identity_number_cipher BYTEA NOT NULL,
    identity_number_iv BYTEA NOT NULL,
    identity_number_last4 VARCHAR(4) NOT NULL,
    issuing_authority VARCHAR(150),
    document_file_name VARCHAR(255),
    document_content_type VARCHAR(100),
    document_cipher BYTEA,
    document_iv BYTEA,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_identity_type CHECK (identity_type IN ('Aadhar Card','Aadhaar Card','Voter ID Card','PAN Card','Form 16','Old MRN','Company'))
);
CREATE INDEX idx_patient_identity_patient ON patient_identity_documents(patient_id);
