ALTER TABLE patients
    ADD COLUMN age INTEGER;

ALTER TABLE patients
    ADD CONSTRAINT chk_patients_age CHECK (age IS NULL OR age BETWEEN 0 AND 150);
