#!/usr/bin/env python3
"""Import the exported Supabase audit_logs CSV into MedAxis PostgreSQL.

Usage (Windows CMD):
  py -m pip install "psycopg[binary]"
  set MEDAXIS_DB_HOST=localhost
  set MEDAXIS_DB_PORT=5432
  set MEDAXIS_DB_NAME=medaxis
  set MEDAXIS_DB_USER=medaxis
  set MEDAXIS_DB_PASSWORD=<your local database password>
  py scripts/import_audit_logs.py C:\\path\\to\\audit_logs_rows.csv

The import is repeatable: legacy_id is unique and existing imported rows are skipped.
Original created_at values and all exported audit fields are retained.
"""
import argparse
import csv
import os
import sys

import psycopg

COLUMNS = (
    "id", "user_id", "user_email", "session_id", "event_type",
    "module", "action", "details", "ip_address", "user_agent", "created_at",
)
ALLOWED_EVENTS = {"LOGIN", "LOGOUT", "PAGE_VIEW", "ACTION"}

def clean(value):
    value = (value or "").strip()
    return value or None

def main():
    parser = argparse.ArgumentParser(description="Import legacy MedAxis audit log CSV")
    parser.add_argument("csv_file", help="Path to audit_logs_rows.csv")
    args = parser.parse_args()

    conninfo = " ".join([
        f"host={os.getenv('MEDAXIS_DB_HOST', 'localhost')}",
        f"port={os.getenv('MEDAXIS_DB_PORT', '5432')}",
        f"dbname={os.getenv('MEDAXIS_DB_NAME', 'medaxis')}",
        f"user={os.getenv('MEDAXIS_DB_USER', 'medaxis')}",
        f"password={os.getenv('MEDAXIS_DB_PASSWORD', 'medaxis_local_only')}",
    ])

    inserted = 0
    skipped = 0
    with open(args.csv_file, "r", encoding="utf-8-sig", newline="") as csvfile:
        reader = csv.DictReader(csvfile)
        missing = set(COLUMNS) - set(reader.fieldnames or [])
        if missing:
            raise SystemExit("CSV is missing required columns: " + ", ".join(sorted(missing)))

        with psycopg.connect(conninfo) as conn:
            with conn.cursor() as cur:
                for line_number, row in enumerate(reader, start=2):
                    try:
                        legacy_id = int(row["id"])
                        event_type = clean(row["event_type"])
                        if event_type not in ALLOWED_EVENTS:
                            raise ValueError(f"Unsupported event_type: {event_type}")

                        cur.execute(
                            """
                            INSERT INTO audit_logs
                              (legacy_id, user_id, user_email, session_id, event_type,
                               module, action, details, ip_address, user_agent, created_at)
                            VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s, %s)
                            ON CONFLICT (legacy_id) WHERE legacy_id IS NOT NULL DO NOTHING
                            """,
                            (
                                legacy_id, clean(row["user_id"]), clean(row["user_email"]),
                                clean(row["session_id"]), event_type, clean(row["module"]),
                                clean(row["action"]), clean(row["details"]),
                                clean(row["ip_address"]), clean(row["user_agent"]),
                                clean(row["created_at"]),
                            ),
                        )
                        if cur.rowcount:
                            inserted += 1
                        else:
                            skipped += 1
                    except Exception as exc:
                        raise RuntimeError(f"Failed at CSV line {line_number}: {exc}") from exc

    print(f"Audit log import complete. Inserted: {inserted}; already present/skipped: {skipped}.")
    print(f"Total rows processed: {inserted + skipped}.")

if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"Import failed: {exc}", file=sys.stderr)
        sys.exit(1)
