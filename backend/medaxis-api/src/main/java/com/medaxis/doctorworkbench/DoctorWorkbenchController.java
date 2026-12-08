package com.medaxis.doctorworkbench;

import java.sql.Date;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/doctor-workbench")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
public class DoctorWorkbenchController {
    private final JdbcTemplate jdbc;

    public DoctorWorkbenchController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/queue")
    public List<Map<String,Object>> queue(Authentication authentication,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso=org.springframework.format.annotation.DateTimeFormat.ISO.DATE) LocalDate date) {
        UUID doctorId = doctorId(authentication);
        LocalDate queueDate = date == null ? LocalDate.now() : date;
        return jdbc.queryForList("""
            SELECT a.id AS "appointmentId", a.appointment_number AS "appointmentNumber",
                   a.patient_id AS "patientId", p.mrn,
                   concat_ws(' ',p.first_name,p.middle_name,p.last_name) AS "patientName",
                   p.date_of_birth AS "dateOfBirth", p.gender, p.mobile,
                   a.department_id AS "departmentId", d.name AS department,
                   a.doctor_id AS "doctorId", doc.name AS doctor,
                   a.appointment_date AS "appointmentDate", a.appointment_time AS "appointmentTime",
                   a.reason, a.status AS "appointmentStatus",
                   c.id AS "consultationId", c.status AS "consultationStatus",
                   c.updated_at AS "consultationUpdatedAt"
            FROM appointments a
            JOIN patients p ON p.id=a.patient_id
            JOIN departments d ON d.id=a.department_id
            JOIN doctors doc ON doc.id=a.doctor_id
            LEFT JOIN consultations c ON c.appointment_id=a.id
            WHERE a.doctor_id=? AND a.appointment_date=?
              AND a.status IN ('Booked','Confirmed','Checked-in','Completed')
            ORDER BY CASE a.status WHEN 'Checked-in' THEN 0 WHEN 'Confirmed' THEN 1 ELSE 2 END,
                     a.appointment_time
            """, doctorId, queueDate);
    }

    @GetMapping("/appointments/{appointmentId}/consultation")
    public Map<String,Object> consultation(@PathVariable UUID appointmentId, Authentication authentication) {
        UUID doctorId = doctorId(authentication);
        Map<String,Object> appointment = appointment(appointmentId, doctorId);
        List<Map<String,Object>> rows = jdbc.queryForList(
            "SELECT * FROM consultations WHERE appointment_id=? AND doctor_id=?", appointmentId, doctorId);
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("appointment", appointment);
        result.put("consultation", rows.isEmpty() ? Map.of() : rows.get(0));
        return result;
    }

    @PutMapping("/appointments/{appointmentId}/consultation")
    @Transactional
    public Map<String,Object> save(@PathVariable UUID appointmentId, Authentication authentication,
                                   @RequestBody Map<String,Object> body) {
        UUID doctorId = doctorId(authentication);
        Map<String,Object> appointment = appointment(appointmentId, doctorId);
        UUID patientId = (UUID) appointment.get("patientId");
        String status = clean(body.get("status"));
        if (status == null) status = "Draft";
        if (!Set.of("Draft","Completed").contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid consultation status.");
        Object followUp = body.get("followUpDate");
        LocalDate followUpDate = followUp == null || followUp.toString().isBlank()
            ? null : LocalDate.parse(followUp.toString());

        Integer exists = jdbc.queryForObject("SELECT count(*) FROM consultations WHERE appointment_id=?", Integer.class, appointmentId);
        if (exists != null && exists > 0) {
            jdbc.update("""
                UPDATE consultations SET chief_complaints=?, history_present_illness=?,
                    blood_pressure=?, pulse=?, temperature=?, respiratory_rate=?, spo2=?, height=?, weight=?,
                    clinical_examination=?, diagnosis=?, treatment_plan=?, medications=?, investigations=?,
                    follow_up_date=?, follow_up_instructions=?, doctor_remarks=?, status=?,
                    updated_at=CURRENT_TIMESTAMP
                WHERE appointment_id=? AND doctor_id=?
                """,
                clean(body.get("chiefComplaints")), clean(body.get("historyPresentIllness")),
                clean(body.get("bloodPressure")), clean(body.get("pulse")), clean(body.get("temperature")),
                clean(body.get("respiratoryRate")), clean(body.get("spo2")), clean(body.get("height")),
                clean(body.get("weight")), clean(body.get("clinicalExamination")), clean(body.get("diagnosis")),
                clean(body.get("treatmentPlan")), clean(body.get("medications")), clean(body.get("investigations")),
                followUpDate == null ? null : Date.valueOf(followUpDate),
                clean(body.get("followUpInstructions")), clean(body.get("doctorRemarks")), status,
                appointmentId, doctorId);
        } else {
            jdbc.update("""
                INSERT INTO consultations(appointment_id,patient_id,doctor_id,chief_complaints,
                    history_present_illness,blood_pressure,pulse,temperature,respiratory_rate,spo2,height,weight,
                    clinical_examination,diagnosis,treatment_plan,medications,investigations,follow_up_date,
                    follow_up_instructions,doctor_remarks,status)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """, appointmentId, patientId, doctorId,
                clean(body.get("chiefComplaints")), clean(body.get("historyPresentIllness")),
                clean(body.get("bloodPressure")), clean(body.get("pulse")), clean(body.get("temperature")),
                clean(body.get("respiratoryRate")), clean(body.get("spo2")), clean(body.get("height")),
                clean(body.get("weight")), clean(body.get("clinicalExamination")), clean(body.get("diagnosis")),
                clean(body.get("treatmentPlan")), clean(body.get("medications")), clean(body.get("investigations")),
                followUpDate == null ? null : Date.valueOf(followUpDate),
                clean(body.get("followUpInstructions")), clean(body.get("doctorRemarks")), status);
        }
        if ("Completed".equals(status)) {
            jdbc.update("""
                UPDATE appointments SET status='Completed', updated_at=CURRENT_TIMESTAMP
                WHERE id=? AND status <> 'Completed'
                """, appointmentId);
            jdbc.update("""
                INSERT INTO appointment_status_history(appointment_id,old_status,new_status)
                SELECT ?, ?, 'Completed'
                WHERE EXISTS (SELECT 1 FROM appointments WHERE id=?)
                  AND NOT EXISTS (SELECT 1 FROM appointment_status_history WHERE appointment_id=? AND new_status='Completed')
                """, appointmentId, appointment.get("appointmentStatus"), appointmentId, appointmentId);
        }
        return jdbc.queryForMap("SELECT * FROM consultations WHERE appointment_id=? AND doctor_id=?", appointmentId, doctorId);
    }

    private Map<String,Object> appointment(UUID appointmentId, UUID doctorId) {
        try {
            return jdbc.queryForMap("""
                SELECT a.id, a.patient_id AS "patientId", a.doctor_id AS "doctorId",
                       a.appointment_number AS "appointmentNumber", a.status AS "appointmentStatus",
                       p.mrn, concat_ws(' ',p.first_name,p.middle_name,p.last_name) AS "patientName"
                FROM appointments a JOIN patients p ON p.id=a.patient_id
                WHERE a.id=? AND a.doctor_id=?
                """, appointmentId, doctorId);
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found for this doctor.");
        }
    }

    private UUID doctorId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        try {
            UUID id = jdbc.queryForObject("""
                SELECT u.doctor_id FROM app_users u
                JOIN app_user_roles r ON r.user_id=u.id
                WHERE LOWER(u.email)=LOWER(?) AND u.is_active=TRUE AND r.role='Doctor'
                  AND u.doctor_id IS NOT NULL
                """, UUID.class, authentication.getName());
            return id;
        } catch (org.springframework.dao.EmptyResultDataAccessException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Your staff account is not linked to an active doctor record. Ask an Administrator to link it in User & Role Management.");
        }
    }

    private String clean(Object value) {
        if (value == null) return null;
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }
}
