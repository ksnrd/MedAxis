ALTER TABLE app_users
    ADD COLUMN doctor_id UUID REFERENCES doctors(id);

CREATE INDEX idx_app_users_doctor_id ON app_users(doctor_id);

CREATE TABLE consultations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID NOT NULL UNIQUE REFERENCES appointments(id) ON DELETE CASCADE,
    patient_id UUID NOT NULL REFERENCES patients(id),
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    chief_complaints TEXT,
    history_present_illness TEXT,
    blood_pressure VARCHAR(40),
    pulse VARCHAR(40),
    temperature VARCHAR(40),
    respiratory_rate VARCHAR(40),
    spo2 VARCHAR(40),
    height VARCHAR(40),
    weight VARCHAR(40),
    clinical_examination TEXT,
    diagnosis TEXT,
    treatment_plan TEXT,
    medications TEXT,
    investigations TEXT,
    follow_up_date DATE,
    follow_up_instructions TEXT,
    doctor_remarks TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'Draft'
        CHECK (status IN ('Draft', 'Completed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_consultations_patient ON consultations(patient_id);
CREATE INDEX idx_consultations_doctor ON consultations(doctor_id, updated_at DESC);
