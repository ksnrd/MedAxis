CREATE TABLE appointment_unavailability (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    scope_type VARCHAR(20) NOT NULL
        CHECK (scope_type IN ('HOSPITAL', 'DEPARTMENT', 'DOCTOR')),
    department_id UUID REFERENCES departments(id),
    doctor_id UUID REFERENCES doctors(id),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    is_full_day BOOLEAN NOT NULL DEFAULT TRUE,
    start_time TIME,
    end_time TIME,
    reason VARCHAR(500),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_unavailability_dates
        CHECK (end_date >= start_date),
    CONSTRAINT chk_unavailability_scope CHECK (
        (scope_type = 'HOSPITAL' AND department_id IS NULL AND doctor_id IS NULL)
        OR
        (scope_type = 'DEPARTMENT' AND department_id IS NOT NULL AND doctor_id IS NULL)
        OR
        (scope_type = 'DOCTOR' AND doctor_id IS NOT NULL AND department_id IS NULL)
    ),
    CONSTRAINT chk_unavailability_time CHECK (
        (is_full_day = TRUE AND start_time IS NULL AND end_time IS NULL)
        OR
        (is_full_day = FALSE AND start_time IS NOT NULL
            AND end_time IS NOT NULL AND end_time > start_time)
    )
);

CREATE INDEX idx_appointment_unavailability_dates
    ON appointment_unavailability(start_date, end_date, is_active);

CREATE INDEX idx_appointment_unavailability_department
    ON appointment_unavailability(department_id, start_date, end_date)
    WHERE is_active = TRUE;

CREATE INDEX idx_appointment_unavailability_doctor
    ON appointment_unavailability(doctor_id, start_date, end_date)
    WHERE is_active = TRUE;
