CREATE TABLE departments (
    id UUID PRIMARY KEY,
    code VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE doctors (
    id UUID PRIMARY KEY,
    doctor_code VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    department_id UUID NOT NULL REFERENCES departments(id),
    specialization VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE op_visits (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    op_number VARCHAR(32) NOT NULL UNIQUE,
    patient_id UUID NOT NULL REFERENCES patients(id),
    department_id UUID NOT NULL REFERENCES departments(id),
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    consultation_type VARCHAR(20) NOT NULL CHECK (consultation_type IN ('New', 'Follow-up')),
    visit_date DATE NOT NULL,
    remarks TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'Registered'
        CHECK (status IN ('Registered', 'Checked-in', 'In Consultation', 'Completed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE SEQUENCE op_visit_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE visit_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    op_visit_id UUID NOT NULL REFERENCES op_visits(id) ON DELETE CASCADE,
    old_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_op_visits_patient ON op_visits(patient_id);
CREATE INDEX idx_op_visits_date ON op_visits(visit_date);
CREATE INDEX idx_op_visits_status ON op_visits(status);
CREATE INDEX idx_doctors_department ON doctors(department_id);

INSERT INTO departments (id, code, name) VALUES
('a1000000-0000-4000-8000-000000000001', 'GEN', 'General Medicine'),
('a1000000-0000-4000-8000-000000000002', 'CARD', 'Cardiology'),
('a1000000-0000-4000-8000-000000000003', 'ORTHO', 'Orthopedics'),
('a1000000-0000-4000-8000-000000000004', 'PEDIA', 'Pediatrics');

INSERT INTO doctors (id, doctor_code, name, department_id, specialization) VALUES
('b1000000-0000-4000-8000-000000000001', 'DOC001', 'Dr. Ananya Rao', 'a1000000-0000-4000-8000-000000000001', 'General Physician'),
('b1000000-0000-4000-8000-000000000002', 'DOC002', 'Dr. Rohan Mehta', 'a1000000-0000-4000-8000-000000000002', 'Cardiologist'),
('b1000000-0000-4000-8000-000000000003', 'DOC003', 'Dr. Kavya Nair', 'a1000000-0000-4000-8000-000000000003', 'Orthopedic'),
('b1000000-0000-4000-8000-000000000004', 'DOC004', 'Dr. Arjun Iyer', 'a1000000-0000-4000-8000-000000000004', 'Pediatrician');