-- MedAxis: Link appointments to OP encounters
-- Run this once in Supabase SQL Editor before converting appointments.

ALTER TABLE public.appointments
ADD COLUMN IF NOT EXISTS linked_op_number TEXT;

CREATE INDEX IF NOT EXISTS idx_appointments_linked_op_number
ON public.appointments (linked_op_number)
WHERE linked_op_number IS NOT NULL;
