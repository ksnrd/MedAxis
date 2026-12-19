package com.medaxis.appointment.unavailability;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AppointmentUnavailabilityService {

    private final JdbcTemplate jdbc;

    public AppointmentUnavailabilityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list() {
        return jdbc.queryForList("""
            SELECT u.id, u.scope_type AS "scopeType",
                   u.department_id AS "departmentId",
                   d.name AS department,
                   u.doctor_id AS "doctorId",
                   doc.name AS doctor,
                   u.start_date AS "startDate",
                   u.end_date AS "endDate",
                   u.is_full_day AS "fullDay",
                   u.start_time AS "startTime",
                   u.end_time AS "endTime",
                   u.reason, u.is_active AS active,
                   u.created_at AS "createdAt"
            FROM appointment_unavailability u
            LEFT JOIN departments d ON d.id = u.department_id
            LEFT JOIN doctors doc ON doc.id = u.doctor_id
            ORDER BY u.start_date DESC, u.created_at DESC
            """);
    }

    @Transactional
    public Map<String, Object> create(UnavailabilityRequest request) {
        String scope = request.scopeType().trim().toUpperCase(Locale.ROOT);

        if (!List.of("HOSPITAL", "DEPARTMENT", "DOCTOR").contains(scope)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Select Hospital, Department or Doctor unavailability.");
        }

        if (request.endDate().isBefore(request.startDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "End date cannot be before start date.");
        }

        if (Boolean.TRUE.equals(request.fullDay())) {
            if (request.startTime() != null || request.endTime() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Full-day unavailability must not include start or end times.");
            }
        } else {
            if (request.startTime() == null || request.endTime() == null
                    || !request.endTime().isAfter(request.startTime())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "For partial-day unavailability, enter a valid start and end time.");
            }
        }

        UUID departmentId = request.departmentId();
        UUID doctorId = request.doctorId();

        if ("HOSPITAL".equals(scope)) {
            if (departmentId != null || doctorId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Hospital-wide unavailability must not specify a department or doctor.");
            }
        } else if ("DEPARTMENT".equals(scope)) {
            if (departmentId == null || doctorId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select a department only for department unavailability.");
            }
            Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM departments WHERE id=? AND active=TRUE",
                Integer.class, departmentId);
            if (exists == null || exists == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select an active department.");
            }
        } else {
            if (doctorId == null || departmentId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select a doctor only for doctor unavailability.");
            }
            Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM doctors WHERE id=? AND active=TRUE",
                Integer.class, doctorId);
            if (exists == null || exists == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select an active doctor.");
            }
        }

        boolean fullDay = Boolean.TRUE.equals(request.fullDay());

        List<Map<String, Object>> conflicts = jdbc.queryForList("""
            SELECT a.id AS "appointmentId",
                   a.appointment_number AS "appointmentNumber",
                   a.appointment_date AS "appointmentDate",
                   a.appointment_time AS "appointmentTime",
                   a.status,
                   p.mrn,
                   concat_ws(' ', p.first_name, p.middle_name, p.last_name) AS "patientName",
                   d.name AS department,
                   doc.name AS doctor
            FROM appointments a
            JOIN patients p ON p.id = a.patient_id
            JOIN departments d ON d.id = a.department_id
            JOIN doctors doc ON doc.id = a.doctor_id
            WHERE a.status <> 'Cancelled'
              AND a.appointment_date BETWEEN ? AND ?
              AND (
                    ? = 'HOSPITAL'
                    OR (? = 'DEPARTMENT' AND a.department_id = ?)
                    OR (? = 'DOCTOR' AND a.doctor_id = ?)
                  )
              AND (
                    ? = TRUE
                    OR (a.appointment_time >= ? AND a.appointment_time < ?)
                  )
            ORDER BY a.appointment_date, a.appointment_time
            """,
            request.startDate(), request.endDate(),
            scope,
            scope, departmentId,
            scope, doctorId,
            fullDay, request.startTime(), request.endTime());

        if (!conflicts.isEmpty()) {
            return Map.of(
                "saved", false,
                "message", "Unavailability was not saved because existing appointments overlap.",
                "conflictCount", conflicts.size(),
                "conflicts", conflicts
            );
        }

        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO appointment_unavailability(
                id, scope_type, department_id, doctor_id,
                start_date, end_date, is_full_day,
                start_time, end_time, reason, is_active
            )
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE)
            """,
            id, scope, departmentId, doctorId,
            request.startDate(), request.endDate(), fullDay,
            fullDay ? null : request.startTime(),
            fullDay ? null : request.endTime(),
            StringUtils.hasText(request.reason()) ? request.reason().trim() : null);

        return Map.of(
            "saved", true,
            "message", "Appointment unavailability saved successfully.",
            "id", id
        );
    }

    @Transactional
    public Map<String, Object> updateStatus(UUID id, boolean active) {
        int updated = jdbc.update("""
            UPDATE appointment_unavailability
            SET is_active = ?, updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """, active, id);

        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Unavailability record not found.");
        }

        return Map.of(
            "id", id,
            "active", active,
            "message", active
                ? "Unavailability activated."
                : "Unavailability deactivated. Eligible appointment slots are restored."
        );
    }
}
