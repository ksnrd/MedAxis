CREATE UNIQUE INDEX uq_doctor_schedule_doctor_date
    ON doctor_schedules(doctor_id, schedule_date);
