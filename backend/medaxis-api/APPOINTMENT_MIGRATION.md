# Appointment migration (local PostgreSQL)

The appointment module now uses the Java API. The migration is deliberately split into schema setup and a local CSV import so patient exports are never committed to this public repository.

## 1. Start PostgreSQL and apply migrations

From `backend/medaxis-api`:

```cmd
docker compose up -d
mvn spring-boot:run
```

Wait for Spring Boot to start successfully. Flyway applies V3 and creates appointment/schedule tables and the two exported doctor records. Keep this terminal running.

## 2. Install the local CSV import dependency

Open a second CMD window, change to `backend/medaxis-api`, and run:

```cmd
py -m pip install "psycopg[binary]>=3.2,<4"
```

## 3. Import the three Supabase exports

Use the actual paths where you saved the CSV exports. Example if they are in Downloads:

```cmd
set DB_URL=postgresql://medaxis:medaxis_local_only@localhost:5432/medaxis
py scripts\import_supabase_exports.py --patients "%USERPROFILE%\Downloads\patients_rows.csv" --appointments "%USERPROFILE%\Downloads\appointments_rows.csv" --schedules "%USERPROFILE%\Downloads\doctor_schedules_rows.csv"
```

Expected result for the supplied exports:

```text
Import complete: 7 patients, 1 schedules, 1 appointments.
No CSV contents were written to the repository.
```

The script:
- Preserves patient, schedule and appointment UUIDs.
- Preserves patient MRNs, appointment number, status, timestamps, doctor IDs and linked OP number.
- Maps department references by department name to the Java department master.
- Is transactional and safe to rerun with the same source IDs.
- Does not overwrite an existing patient with the same source UUID.

If an ID, MRN, appointment number or reference conflicts with an existing row, the import stops and rolls back rather than silently merging unrelated records.

## 4. API endpoints

- `GET /api/doctor-schedules`
- `POST /api/doctor-schedules`
- `DELETE /api/doctor-schedules/{id}`
- `GET /api/appointment-reference-data`
- `GET /api/appointment-slots?doctorId={uuid}&date=YYYY-MM-DD`
- `GET /api/appointments`
- `POST /api/appointments`
- `PATCH /api/appointments/{id}/status`
- `PUT /api/appointments/{id}/reschedule`

Appointment creation validates the patient, department/doctor relationship, configured schedule and slot uniqueness on the server. Cancelled appointments do not reserve a slot.

## 5. Important

The CSV files contain patient information. Keep them outside the repository and do not upload them to GitHub. The current prototype's Supabase sign-in is still separate from the Java API; do not expose this unauthenticated API to the public internet or use real patient data in a production environment until backend authentication, authorization and audit controls are implemented.
