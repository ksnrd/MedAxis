-- MedAxis Appointment Management
-- Run in Supabase SQL Editor before using Appointment Management.

CREATE TABLE IF NOT EXISTS public.appointments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    appointment_number TEXT NOT NULL UNIQUE,
    patient_id UUID NOT NULL REFERENCES public.patients(id) ON DELETE CASCADE,
    mrn TEXT NOT NULL,
    patient_name TEXT NOT NULL,
    department_id TEXT NOT NULL,
    department_name TEXT NOT NULL,
    doctor_id TEXT NOT NULL,
    doctor_name TEXT NOT NULL,
    appointment_date DATE NOT NULL,
    appointment_time TIME NOT NULL,
    reason TEXT,
    status TEXT NOT NULL DEFAULT 'Booked'
        CHECK (status IN ('Booked', 'Confirmed', 'Checked-in', 'Completed', 'Cancelled')),
    created_by UUID DEFAULT auth.uid(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Prevent two active appointments for the same doctor and time.
CREATE UNIQUE INDEX IF NOT EXISTS uq_appointments_doctor_slot_active
    ON public.appointments (doctor_id, appointment_date, appointment_time)
    WHERE status <> 'Cancelled';

CREATE INDEX IF NOT EXISTS idx_appointments_date_status
    ON public.appointments (appointment_date, status);

CREATE INDEX IF NOT EXISTS idx_appointments_patient
    ON public.appointments (patient_id, appointment_date DESC);

ALTER TABLE public.appointments ENABLE ROW LEVEL SECURITY;

GRANT SELECT, INSERT, UPDATE, DELETE
    ON public.appointments TO authenticated;

DROP POLICY IF EXISTS "Authenticated users can manage appointments"
    ON public.appointments;

CREATE POLICY "Authenticated users can manage appointments"
    ON public.appointments
    FOR ALL
    TO authenticated
    USING (true)
    WITH CHECK (true);
