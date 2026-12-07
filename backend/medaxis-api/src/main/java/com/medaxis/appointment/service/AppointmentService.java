package com.medaxis.appointment.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medaxis.appointment.dto.AppointmentCreateRequest;
import com.medaxis.patient.repository.PatientRepository;

@Service
public class AppointmentService {
    private final JdbcTemplate jdbc;
    private final PatientRepository patients;

    public AppointmentService(JdbcTemplate jdbc, PatientRepository patients) {
        this.jdbc = jdbc;
        this.patients = patients;
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> list() {
        return jdbc.queryForList("""
            SELECT a.id, a.appointment_number AS "appointmentNumber",
                   a.patient_id AS "patientId", p.mrn,
                   concat_ws(' ', p.first_name, p.middle_name, p.last_name) AS "patientName",
                   a.department_id AS "departmentId", d.name AS department,
                   a.doctor_id AS "doctorId", doc.name AS doctor,
                   a.appointment_date AS "appointmentDate", a.appointment_time AS "appointmentTime",
                   a.reason, a.status, a.created_at AS "createdAt",
                   a.linked_op_number AS "linkedOpNumber"
            FROM appointments a
            JOIN patients p ON p.id=a.patient_id
            JOIN departments d ON d.id=a.department_id
            JOIN doctors doc ON doc.id=a.doctor_id
            ORDER BY a.appointment_date DESC, a.appointment_time DESC
            LIMIT 1000
            """);
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> referenceData() {
        return jdbc.queryForList("""
            SELECT doc.id AS "doctorId", doc.name AS doctor,
                   d.id AS "departmentId", d.name AS department
            FROM doctors doc JOIN departments d ON d.id=doc.department_id
            WHERE doc.active=true AND d.active=true
            ORDER BY d.name, doc.name
            """);
    }

    @Transactional(readOnly = true)
    public List<Map<String,Object>> slots(UUID doctorId, LocalDate date) {
        return jdbc.queryForList("""
            SELECT to_char(slot_time, 'HH24:MI') AS time,
                   EXISTS (
                     SELECT 1 FROM appointments a
                     WHERE a.doctor_id=? AND a.appointment_date=?
                       AND a.appointment_time=slot_time::time AND a.status <> 'Cancelled'
                   ) AS booked
            FROM doctor_schedules s
            CROSS JOIN LATERAL generate_series(
                (s.schedule_date + s.start_time),
                (s.schedule_date + s.end_time) - make_interval(mins => s.slot_duration_minutes),
                make_interval(mins => s.slot_duration_minutes)
            ) AS slot_time
            WHERE s.doctor_id=? AND s.schedule_date=? AND s.is_active=true
            ORDER BY slot_time
            """, doctorId, date, doctorId, date);
    }

    @Transactional
    public Map<String,Object> create(AppointmentCreateRequest request) {
        if (patients.findById(request.patientId()).isEmpty())
            throw new IllegalArgumentException("Patient not found.");
        Integer validDoctor = jdbc.queryForObject("""
            SELECT count(*) FROM doctors
            WHERE id=? AND department_id=? AND active=true
            """, Integer.class, request.doctorId(), request.departmentId());
        if (validDoctor == null || validDoctor == 0)
            throw new IllegalArgumentException("Please select an active doctor belonging to the selected department.");
        Integer validSlot = jdbc.queryForObject("""
            SELECT count(*) FROM doctor_schedules s
            WHERE s.doctor_id=? AND s.department_id=? AND s.schedule_date=?
              AND s.is_active=true
              AND ? >= s.start_time AND ? < s.end_time
              AND mod(extract(epoch FROM (? - s.start_time))/60, s.slot_duration_minutes::numeric)=0
            """, Integer.class, request.doctorId(), request.departmentId(),
            request.appointmentDate(), request.appointmentTime(), request.appointmentTime(),
            request.appointmentTime());
        if (validSlot == null || validSlot == 0)
            throw new IllegalArgumentException("The selected time is not available in the doctor's schedule.");
        long seq = jdbc.queryForObject("SELECT nextval('appointment_number_seq')", Long.class);
        String number = "APT" + request.appointmentDate().toString().replace("-", "")
            + String.format("%06d", seq);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                INSERT INTO appointments(id, appointment_number, patient_id, department_id,
                    doctor_id, appointment_date, appointment_time, reason, status)
                VALUES (?,?,?,?,?,?,?,?, 'Booked')
                """, id, number, request.patientId(), request.departmentId(), request.doctorId(),
                request.appointmentDate(), request.appointmentTime(), clean(request.reason()));
            jdbc.update("""
                INSERT INTO appointment_status_history(appointment_id, old_status, new_status)
                VALUES (?, NULL, 'Booked')
                """, id);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("This doctor slot has already been booked.");
        }
        return jdbc.queryForMap("""
            SELECT a.id, a.appointment_number AS "appointmentNumber", a.patient_id AS "patientId",
                   p.mrn, concat_ws(' ',p.first_name,p.middle_name,p.last_name) AS "patientName",
                   a.department_id AS "departmentId", d.name AS department,
                   a.doctor_id AS "doctorId", doc.name AS doctor,
                   a.appointment_date AS "appointmentDate", a.appointment_time AS "appointmentTime",
                   a.reason, a.status, a.created_at AS "createdAt", a.linked_op_number AS "linkedOpNumber"
            FROM appointments a JOIN patients p ON p.id=a.patient_id
            JOIN departments d ON d.id=a.department_id JOIN doctors doc ON doc.id=a.doctor_id
            WHERE a.id=?
            """, id);
    }

    @Transactional
    public Map<String,Object> updateStatus(UUID id, String status) {
        String old = jdbc.query("SELECT status FROM appointments WHERE id=?",
            rs -> rs.next() ? rs.getString(1) : null, id);
        if (old == null) throw new IllegalArgumentException("Appointment not found.");
        if (!old.equals(status)) {
            jdbc.update("UPDATE appointments SET status=?, updated_at=CURRENT_TIMESTAMP WHERE id=?", status, id);
            jdbc.update("""
                INSERT INTO appointment_status_history(appointment_id, old_status, new_status)
                VALUES (?,?,?)
                """, id, old, status);
        }
        return byId(id);
    }

    @Transactional
    public Map<String,Object> reschedule(UUID id, LocalDate date, LocalTime time) {
        Map<String,Object> current = jdbc.queryForMap(
            "SELECT doctor_id, department_id, status FROM appointments WHERE id=?", id);
        if ("Cancelled".equals(current.get("status")) || "Completed".equals(current.get("status")))
            throw new IllegalArgumentException("Cancelled or completed appointments cannot be rescheduled.");
        UUID doctorId=(UUID)current.get("doctor_id");
        UUID departmentId=(UUID)current.get("department_id");
        Integer valid = jdbc.queryForObject("""
            SELECT count(*) FROM doctor_schedules s
            WHERE s.doctor_id=? AND s.department_id=? AND s.schedule_date=? AND s.is_active=true
              AND ? >= s.start_time AND ? < s.end_time
              AND mod(extract(epoch FROM (? - s.start_time))/60, s.slot_duration_minutes)=0
            """, Integer.class, doctorId, departmentId, date, time, time, time);
        if(valid==null || valid==0) throw new IllegalArgumentException("The selected time is not in the doctor's active schedule.");
        try {
            jdbc.update("UPDATE appointments SET appointment_date=?, appointment_time=?, updated_at=CURRENT_TIMESTAMP WHERE id=?",
                date,time,id);
        } catch(DuplicateKeyException ex) {
            throw new IllegalArgumentException("This doctor slot has already been booked.");
        }
        return byId(id);
    }

    private Map<String,Object> byId(UUID id) {
        return jdbc.queryForMap("""
            SELECT a.id, a.appointment_number AS "appointmentNumber", a.patient_id AS "patientId",
                   p.mrn, concat_ws(' ',p.first_name,p.middle_name,p.last_name) AS "patientName",
                   a.department_id AS "departmentId", d.name AS department,
                   a.doctor_id AS "doctorId", doc.name AS doctor,
                   a.appointment_date AS "appointmentDate", a.appointment_time AS "appointmentTime",
                   a.reason, a.status, a.created_at AS "createdAt", a.linked_op_number AS "linkedOpNumber"
            FROM appointments a JOIN patients p ON p.id=a.patient_id
            JOIN departments d ON d.id=a.department_id JOIN doctors doc ON doc.id=a.doctor_id
            WHERE a.id=?
            """, id);
    }
    private String clean(String value) { return value==null || value.isBlank() ? null : value.trim(); }
}
