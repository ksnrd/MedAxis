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
        UUID departmentId = jdbc.queryForObject(
            "SELECT department_id FROM doctors WHERE id=?", UUID.class, doctorId);

        List<Map<String,Object>> slots = jdbc.queryForList("""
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

        return slots.stream()
            .filter(slot -> !isUnavailable(
                departmentId, doctorId, date,
                LocalTime.parse(slot.get("time").toString())))
            .toList();
    }

    @Transactional
    public Map<String,Object> create(AppointmentCreateRequest request) {
        if (request.appointmentDate().isBefore(LocalDate.now()) ||
            (request.appointmentDate().equals(LocalDate.now()) && request.appointmentTime().isBefore(LocalTime.now())))
            throw new IllegalArgumentException("Appointment date and time cannot be in the past.");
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
        if (isUnavailable(request.departmentId(), request.doctorId(),
                request.appointmentDate(), request.appointmentTime()))
            throw new IllegalArgumentException("This appointment slot is blocked due to an active unavailability period. Please select another time.");
        Integer held = jdbc.queryForObject("""
            SELECT count(*) FROM public_booking_slot_holds
            WHERE doctor_id=? AND appointment_date=? AND appointment_time=?
              AND status='HELD' AND expires_at>CURRENT_TIMESTAMP
            """, Integer.class, request.doctorId(), request.appointmentDate(), request.appointmentTime());
        if (held != null && held > 0)
            throw new IllegalArgumentException("This doctor slot is temporarily reserved for an online payment. Please select another time.");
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
              AND mod(extract(epoch FROM (? - s.start_time))/60, s.slot_duration_minutes::numeric)=0
            """, Integer.class, doctorId, departmentId, date, time, time, time);
        if(valid==null || valid==0) throw new IllegalArgumentException("The selected time is not in the doctor's active schedule.");
        if (isUnavailable(departmentId, doctorId, date, time))
            throw new IllegalArgumentException("This appointment slot is blocked due to an active unavailability period. Please select another time.");
        try {
            String oldStatus = (String) current.get("status");
            jdbc.update("UPDATE appointments SET appointment_date=?, appointment_time=?, status='Booked', updated_at=CURRENT_TIMESTAMP WHERE id=?",
                date,time,id);
            if (!"Booked".equals(oldStatus)) {
                jdbc.update("""
                    INSERT INTO appointment_status_history(appointment_id,old_status,new_status)
                    VALUES (?,?, 'Booked')
                    """, id, oldStatus);
            }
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
    @Transactional(readOnly = true)
    public List<Map<String,Object>> schedules() {
        return jdbc.queryForList("""
            SELECT s.id, s.doctor_id, s.department_id, doc.name AS doctor_name,
                   d.name AS department_name, s.schedule_date, s.start_time, s.end_time,
                   s.slot_duration_minutes, s.is_active, s.created_at, s.updated_at
            FROM doctor_schedules s
            JOIN doctors doc ON doc.id=s.doctor_id
            JOIN departments d ON d.id=s.department_id
            ORDER BY s.schedule_date DESC, d.name, doc.name
            """);
    }

    @Transactional
    public Map<String,Object> saveSchedule(com.medaxis.appointment.dto.DoctorScheduleRequest request) {
        if (!request.endTime().isAfter(request.startTime()))
            throw new IllegalArgumentException("End time must be after start time.");
        long totalMinutes = java.time.Duration.between(request.startTime(), request.endTime()).toMinutes();
        if (totalMinutes % request.slotDurationMinutes() != 0)
            throw new IllegalArgumentException("Working hours must divide evenly into the selected slot duration.");
        Integer validDoctor = jdbc.queryForObject("""
            SELECT count(*) FROM doctors
            WHERE id=? AND department_id=? AND active=true
            """, Integer.class, request.doctorId(), request.departmentId());
        if (validDoctor == null || validDoctor == 0)
            throw new IllegalArgumentException("Please select an active doctor belonging to the selected department.");
        Integer outside = jdbc.queryForObject("""
            SELECT count(*) FROM appointments a
            WHERE a.doctor_id=? AND a.appointment_date=? AND a.status <> 'Cancelled'
              AND (a.appointment_time < ? OR a.appointment_time >= ? OR
                   mod(extract(epoch FROM (a.appointment_time - ?))/60, ?::numeric) <> 0)
            """, Integer.class, request.doctorId(), request.scheduleDate(),
            request.startTime(), request.endTime(), request.startTime(),
            request.slotDurationMinutes());
        if (outside != null && outside > 0)
            throw new IllegalArgumentException("Existing appointments fall outside the proposed schedule. Reschedule them before changing availability.");
        UUID scheduleId = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO doctor_schedules(id,doctor_id,department_id,schedule_date,start_time,end_time,
                slot_duration_minutes,is_active)
            VALUES (?,?,?,?,?,?,?,true)
            ON CONFLICT (doctor_id,schedule_date) DO UPDATE SET
                department_id=EXCLUDED.department_id,start_time=EXCLUDED.start_time,
                end_time=EXCLUDED.end_time,slot_duration_minutes=EXCLUDED.slot_duration_minutes,
                is_active=true,updated_at=CURRENT_TIMESTAMP
            """, scheduleId, request.doctorId(), request.departmentId(), request.scheduleDate(),
            request.startTime(), request.endTime(), request.slotDurationMinutes());
        return jdbc.queryForMap("""
            SELECT s.id,s.doctor_id,s.department_id,doc.name AS doctor_name,d.name AS department_name,
                   s.schedule_date,s.start_time,s.end_time,s.slot_duration_minutes,s.is_active,
                   s.created_at,s.updated_at
            FROM doctor_schedules s JOIN doctors doc ON doc.id=s.doctor_id
            JOIN departments d ON d.id=s.department_id
            WHERE s.doctor_id=? AND s.schedule_date=?
            """, request.doctorId(), request.scheduleDate());
    }

    @Transactional
    public void deleteSchedule(UUID id) {
        Integer booked = jdbc.queryForObject("""
            SELECT count(*) FROM appointments a JOIN doctor_schedules s
              ON s.doctor_id=a.doctor_id AND s.schedule_date=a.appointment_date
            WHERE s.id=? AND a.status <> 'Cancelled'
            """, Integer.class, id);
        if (booked != null && booked > 0)
            throw new IllegalArgumentException("This schedule has active appointments. Reschedule or cancel them before removing availability.");
        int deleted = jdbc.update("DELETE FROM doctor_schedules WHERE id=?", id);
        if (deleted == 0) throw new IllegalArgumentException("Doctor schedule not found.");
    }


    private boolean isUnavailable(UUID departmentId, UUID doctorId,
                                  LocalDate date, LocalTime time) {
        Integer count = jdbc.queryForObject("""
            SELECT COUNT(*)
            FROM appointment_unavailability u
            WHERE u.is_active = TRUE
              AND ? BETWEEN u.start_date AND u.end_date
              AND (
                    u.scope_type = 'HOSPITAL'
                    OR (u.scope_type = 'DEPARTMENT' AND u.department_id = ?)
                    OR (u.scope_type = 'DOCTOR' AND u.doctor_id = ?)
                  )
              AND (
                    u.is_full_day = TRUE
                    OR (? >= u.start_time AND ? < u.end_time)
                  )
            """, Integer.class, date, departmentId, doctorId, time, time);

        return count != null && count > 0;
    }

    private String clean(String value) { return value==null || value.isBlank() ? null : value.trim(); }
}
