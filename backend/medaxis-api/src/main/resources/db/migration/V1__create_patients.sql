CREATE SEQUENCE patient_mrn_seq START WITH 100001 INCREMENT BY 1;

CREATE TABLE patients (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    mrn VARCHAR(24) NOT NULL UNIQUE,
    first_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    last_name VARCHAR(100) NOT NULL,
    date_of_birth DATE NOT NULL,
    gender VARCHAR(20) NOT NULL,
    blood_group VARCHAR(10),
    marital_status VARCHAR(20),
    mobile VARCHAR(20) NOT NULL,
    email VARCHAR(254),
    address TEXT NOT NULL,
    country VARCHAR(100),
    state VARCHAR(100),
    city VARCHAR(100),
    pin_code VARCHAR(12),
    post_office VARCHAR(150),
    emergency_contact_name VARCHAR(150),
    emergency_contact_mobile VARCHAR(20),
    emergency_contact_relationship VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_patients_gender CHECK (gender IN ('Male', 'Female', 'Other')),
    CONSTRAINT chk_patients_blood_group CHECK (blood_group IS NULL OR blood_group IN ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-', 'Unknown'))
);

CREATE INDEX idx_patients_name ON patients (LOWER(last_name), LOWER(first_name));
CREATE INDEX idx_patients_mobile ON patients (mobile);
