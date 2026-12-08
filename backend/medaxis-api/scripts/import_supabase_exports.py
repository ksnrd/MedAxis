#!/usr/bin/env python3
"""
Import Supabase CSV exports into the local MedAxis PostgreSQL database.
The CSV files are intentionally not stored in this repository.

Usage:
  pip install "psycopg[binary]>=3.2,<4"
  set DB_URL=postgresql://medaxis:medaxis_local_only@localhost:5432/medaxis
  python scripts/import_supabase_exports.py --patients patients_rows.csv --appointments appointments_rows.csv --schedules doctor_schedules_rows.csv

Run only after the backend has started once and Flyway V3 has completed.
The import is transactional and safe to rerun for identical source IDs.
"""
import argparse
import csv
import os
from datetime import date, datetime, time
from pathlib import Path
from uuid import UUID
import psycopg


def rows(path):
    with Path(path).open("r", encoding="utf-8-sig", newline="") as handle:
        return list(csv.DictReader(handle))


def value(row, key):
    raw = row.get(key)
    if raw is None:
        return None
    raw = raw.strip()
    return raw or None


def parse_uuid(raw):
    return UUID(raw) if raw else None


def parse_date(raw):
    return date.fromisoformat(raw) if raw else None


def parse_time(raw):
    return time.fromisoformat(raw) if raw else None


def parse_timestamp(raw):
    if not raw:
        return None
    return datetime.fromisoformat(raw.replace("Z", "+00:00"))


def department_id(cur, name):
    cur.execute("SELECT id FROM departments WHERE lower(name)=lower(%s)", (name,))
    found = cur.fetchone()
    if not found:
        raise ValueError(f"Department not found in MedAxis reference data: {name}")
    return found[0]


def import_patients(cur, data):
    for r in data:
        created = parse_timestamp(value(r, "created_at"))
        cur.execute("""
            INSERT INTO patients (
                id,mrn,first_name,middle_name,last_name,date_of_birth,gender,blood_group,
                marital_status,mobile,email,address,country,state,city,pin_code,post_office,
                emergency_contact_name,emergency_contact_mobile,emergency_contact_relationship,
                created_at,updated_at
            ) VALUES (
                %s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,
                COALESCE(%s,CURRENT_TIMESTAMP),COALESCE(%s,CURRENT_TIMESTAMP)
            ) ON CONFLICT (id) DO NOTHING
        """, (
            parse_uuid(value(r,"id")), value(r,"mrn"), value(r,"first_name"), value(r,"middle_name"),
            value(r,"last_name"), parse_date(value(r,"date_of_birth")), value(r,"gender"),
            value(r,"blood_group"), value(r,"marital_status"), value(r,"phone"),
            value(r,"email"), value(r,"address"), value(r,"country"), value(r,"state"),
            value(r,"city"), value(r,"pin_code"), value(r,"post_office"),
            value(r,"emergency_contact_name"), value(r,"emergency_contact_phone"),
            value(r,"emergency_contact_relationship"), created, created
        ))
        cur.execute("SELECT mrn FROM patients WHERE id=%s", (parse_uuid(value(r,"id")),))
        existing = cur.fetchone()
        if not existing or existing[0] != value(r,"mrn"):
            raise ValueError(f"Patient ID/MRN conflict for source patient {value(r,'id')}")


def import_schedules(cur, data):
    for r in data:
        dept = department_id(cur, value(r,"department_name"))
        cur.execute("""
            INSERT INTO doctor_schedules (
                id,doctor_id,department_id,schedule_date,start_time,end_time,
                slot_duration_minutes,is_active,created_by,created_at,updated_at
            ) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,
                COALESCE(%s,CURRENT_TIMESTAMP),COALESCE(%s,CURRENT_TIMESTAMP))
            ON CONFLICT (id) DO NOTHING
        """, (
            parse_uuid(value(r,"id")), parse_uuid(value(r,"doctor_id")), dept, parse_date(value(r,"schedule_date")),
            parse_time(value(r,"start_time")), parse_time(value(r,"end_time")),
            int(value(r,"slot_duration_minutes")), value(r,"is_active").lower() == "true",
            parse_uuid(value(r,"created_by")), parse_timestamp(value(r,"created_at")),
            parse_timestamp(value(r,"updated_at"))
        ))
        cur.execute("SELECT doctor_id, department_id FROM doctor_schedules WHERE id=%s",
                    (parse_uuid(value(r,"id")),))
        saved = cur.fetchone()
        if not saved or str(saved[0]) != value(r,"doctor_id") or str(saved[1]) != str(dept):
            raise ValueError(f"Schedule ID conflict for source schedule {value(r,'id')}")


def import_appointments(cur, data):
    for r in data:
        dept = department_id(cur, value(r,"department_name"))
        created = parse_timestamp(value(r,"created_at"))
        updated = parse_timestamp(value(r,"updated_at")) or created
        cur.execute("""
            INSERT INTO appointments (
                id,appointment_number,patient_id,department_id,doctor_id,
                appointment_date,appointment_time,reason,status,created_by,
                linked_op_number,created_at,updated_at
            ) VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,
                COALESCE(%s,CURRENT_TIMESTAMP),COALESCE(%s,CURRENT_TIMESTAMP))
            ON CONFLICT (id) DO NOTHING
        """, (
            parse_uuid(value(r,"id")), value(r,"appointment_number"), parse_uuid(value(r,"patient_id")), dept,
            parse_uuid(value(r,"doctor_id")), parse_date(value(r,"appointment_date")),
            parse_time(value(r,"appointment_time")), value(r,"reason"),
            value(r,"status"), parse_uuid(value(r,"created_by")), value(r,"linked_op_number"),
            created, updated
        ))
        cur.execute("SELECT appointment_number, patient_id FROM appointments WHERE id=%s",
                    (parse_uuid(value(r,"id")),))
        saved = cur.fetchone()
        if not saved or saved[0] != value(r,"appointment_number") or str(saved[1]) != value(r,"patient_id"):
            raise ValueError(f"Appointment ID conflict for source appointment {value(r,'id')}")
        cur.execute("""
            INSERT INTO appointment_status_history(appointment_id,old_status,new_status)
            SELECT %s,NULL,%s
            WHERE NOT EXISTS (
                SELECT 1 FROM appointment_status_history
                WHERE appointment_id=%s AND old_status IS NULL AND new_status=%s
            )
        """, (parse_uuid(value(r,"id")), value(r,"status"), parse_uuid(value(r,"id")), value(r,"status")))


def import_medical_history(cur, data):
    for r in data:
        source_id = parse_uuid(value(r, "id"))
        patient_id = parse_uuid(value(r, "patient_id"))
        created = parse_timestamp(value(r, "created_at"))
        cur.execute("""
            INSERT INTO patient_medical_history (
                id, patient_id, history_type, title, description, recorded_date, created_at
            ) VALUES (%s,%s,%s,%s,%s,%s,COALESCE(%s,CURRENT_TIMESTAMP))
            ON CONFLICT (id) DO NOTHING
        """, (
            source_id, patient_id, value(r, "history_type"), value(r, "title"),
            value(r, "description"), parse_date(value(r, "recorded_date")), created
        ))
        cur.execute("""
            SELECT patient_id, history_type, title
            FROM patient_medical_history WHERE id=%s
        """, (source_id,))
        saved = cur.fetchone()
        if not saved or str(saved[0]) != str(patient_id) or saved[1] != value(r, "history_type") or saved[2] != value(r, "title"):
            raise ValueError(f"Medical history ID/patient/content conflict for source record {source_id}")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--patients")
    parser.add_argument("--appointments")
    parser.add_argument("--schedules")
    parser.add_argument("--medical-history")
    args = parser.parse_args()
    if not any((args.patients, args.appointments, args.schedules, args.medical_history)):
        parser.error("Provide at least one CSV export argument.")
    db_url = os.getenv("DB_URL", "postgresql://medaxis:medaxis_local_only@localhost:5432/medaxis")
    patient_rows = rows(args.patients) if args.patients else []
    appointment_rows = rows(args.appointments) if args.appointments else []
    schedule_rows = rows(args.schedules) if args.schedules else []
    history_rows = rows(args.medical_history) if args.medical_history else []
    with psycopg.connect(db_url) as conn:
        with conn.cursor() as cur:
            import_patients(cur, patient_rows)
            import_schedules(cur, schedule_rows)
            import_appointments(cur, appointment_rows)
            if history_rows:
                import_medical_history(cur, history_rows)
    print(f"Import complete: {len(patient_rows)} patients, {len(schedule_rows)} schedules, "
          f"{len(appointment_rows)} appointments, {len(history_rows)} medical history records.")
    print("No CSV contents were written to the repository.")


if __name__ == "__main__":
    main()
