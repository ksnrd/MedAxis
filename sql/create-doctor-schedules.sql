-- MedAxis Doctor Date-wise Availability and Appointment Slots
-- Run in Supabase SQL Editor before using Doctor Slot Configuration.

CREATE TABLE IF NOT EXISTS public.doctor_schedules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    doctor_id TEXT NOT NULL,
    department_id TEXT NOT NULL,
    doctor_name TEXT NOT NULL,
    department_name TEXT NOT NULL,
    schedule_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    slot_duration_minutes INTEGER NOT NULL
        CHECK (slot_duration_minutes IN (10, 15, 20, 30, 45, 60)),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NOT NULL REFERENCES auth.users(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_doctor_schedule_time CHECK (end_time > start_time),
    CONSTRAINT uq_doctor_schedule_date UNIQUE (doctor_id, schedule_date)
);

CREATE INDEX IF NOT EXISTS idx_doctor_schedules_date_doctor
    ON public.doctor_schedules (schedule_date, doctor_id);

ALTER TABLE public.doctor_schedules ENABLE ROW LEVEL SECURITY;

GRANT SELECT, INSERT, UPDATE, DELETE ON public.doctor_schedules TO authenticated;

DROP POLICY IF EXISTS "Authenticated users can view doctor schedules"
    ON public.doctor_schedules;
CREATE POLICY "Authenticated users can view doctor schedules"
    ON public.doctor_schedules FOR SELECT TO authenticated
    USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can create doctor schedules"
    ON public.doctor_schedules;
CREATE POLICY "Authenticated users can create doctor schedules"
    ON public.doctor_schedules FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = created_by);

DROP POLICY IF EXISTS "Authenticated users can update doctor schedules"
    ON public.doctor_schedules;
CREATE POLICY "Authenticated users can update doctor schedules"
    ON public.doctor_schedules FOR UPDATE TO authenticated
    USING (TRUE)
    WITH CHECK (TRUE);

DROP POLICY IF EXISTS "Authenticated users can delete doctor schedules"
    ON public.doctor_schedules;
CREATE POLICY "Authenticated users can delete doctor schedules"
    ON public.doctor_schedules FOR DELETE TO authenticated
    USING (TRUE);

-- Prototype policy: any authenticated staff member can configure schedules.
-- Restrict schedule administration to authorized roles when RBAC is enabled.
