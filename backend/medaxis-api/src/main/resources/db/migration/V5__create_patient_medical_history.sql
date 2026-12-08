CREATE TABLE patient_medical_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id UUID NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
    history_type VARCHAR(40) NOT NULL,
    title VARCHAR(160) NOT NULL,
    description TEXT,
    recorded_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_patient_history_type CHECK (
        history_type IN ('Medical Condition', 'Surgery', 'Allergy', 'Medication', 'Family History', 'Other')
    )
);

CREATE INDEX idx_patient_medical_history_patient_date
    ON patient_medical_history (patient_id, recorded_date DESC, created_at DESC);
