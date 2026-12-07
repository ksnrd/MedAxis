CREATE SEQUENCE appointment_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE doctor_schedules (
    id UUID PRIMARY KEY,
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    department_id UUID NOT NULL REFERENCES departments(id),
    schedule_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    slot_duration_minutes INTEGER NOT NULL CHECK (slot_duration_minutes > 0),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_schedule_time CHECK (end_time > start_time)
);

CREATE INDEX idx_doctor_schedules_lookup
    ON doctor_schedules(doctor_id, schedule_date, is_active);

CREATE TABLE appointments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_number VARCHAR(40) NOT NULL UNIQUE,
    patient_id UUID NOT NULL REFERENCES patients(id),
    department_id UUID NOT NULL REFERENCES departments(id),
    doctor_id UUID NOT NULL REFERENCES doctors(id),
    appointment_date DATE NOT NULL,
    appointment_time TIME NOT NULL,
    reason TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'Booked'
        CHECK (status IN ('Booked', 'Confirmed', 'Checked-in', 'Completed', 'Cancelled')),
    created_by UUID,
    linked_op_number VARCHAR(40),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_appointments_date ON appointments(appointment_date);
CREATE INDEX idx_appointments_patient ON appointments(patient_id);
CREATE INDEX idx_appointments_doctor_date ON appointments(doctor_id, appointment_date);

CREATE UNIQUE INDEX uq_appointments_active_doctor_slot
    ON appointments(doctor_id, appointment_date, appointment_time)
    WHERE status <> 'Cancelled';

CREATE TABLE appointment_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_id UUID NOT NULL REFERENCES appointments(id) ON DELETE CASCADE,
    old_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_appointment_status_history
    ON appointment_status_history(appointment_id, changed_at);

-- Retain the doctor IDs from the Supabase export. Department IDs are mapped
-- to the existing MedAxis department records by department name during import.
INSERT INTO doctors (id, doctor_code, name, department_id, specialization)
VALUES
('f8d71bd0-a8d6-4dea-add2-8e520f1ace25', 'SUPA-PRIYA-NAIR', 'Dr. Priya Nair',
 'a1000000-0000-4000-8000-000000000002', 'Cardiology'),
('041d0a78-23cb-4768-afa1-90306a423430', 'SUPA-KAVYA-SHARMA', 'Dr. Kavya Sharma',
 'a1000000-0000-4000-8000-000000000004', 'Pediatrics')
ON CONFLICT (id) DO NOTHING;
