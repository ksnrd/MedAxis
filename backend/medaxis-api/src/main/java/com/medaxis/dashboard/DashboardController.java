package com.medaxis.dashboard;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Shared, hospital-wide operational dashboard. All authenticated staff roles
 * receive the same aggregate statistics; clinical record access remains
 * governed by the individual module endpoints and their existing permissions.
 */
@RestController
@RequestMapping("/api/dashboard")
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
public class DashboardController {
    private final JdbcTemplate jdbc;

    public DashboardController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(
            Authentication authentication,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.withDayOfMonth(1) : from;
        if (start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The start date must be on or before the end date.");
        }

        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("totalPatients", scalar("SELECT COUNT(*) FROM patients"));
        counts.put("registrations", scalar(
            "SELECT COUNT(*) FROM patients WHERE created_at::date BETWEEN ? AND ?", start, end));
        counts.put("appointments", scalar(
            "SELECT COUNT(*) FROM appointments WHERE appointment_date BETWEEN ? AND ?", start, end));
        counts.put("encounters", scalar(
            "SELECT COUNT(*) FROM op_visits WHERE visit_date BETWEEN ? AND ?", start, end));
        counts.put("completedConsultations", scalar("""
            SELECT COUNT(*) FROM consultations c
            JOIN appointments a ON a.id = c.appointment_id
            WHERE c.status = 'Completed' AND a.appointment_date BETWEEN ? AND ?
            """, start, end));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("from", start);
        result.put("to", end);
        result.put("summary", counts);
        result.put("recentRegistrations", jdbc.queryForList("""
            SELECT mrn, concat_ws(' ', first_name, middle_name, last_name) AS "patientName",
                   gender, mobile, to_char(created_at, 'DD Mon YYYY HH12:MI AM') AS "registeredOn"
            FROM patients
            WHERE created_at::date BETWEEN ? AND ?
            ORDER BY created_at DESC
            LIMIT 10
            """, start, end));
        result.put("registrationTrend", jdbc.queryForList("""
            SELECT to_char(created_at::date, 'YYYY-MM-DD') AS date, COUNT(*) AS registrations
            FROM patients
            WHERE created_at::date BETWEEN ? AND ?
            GROUP BY created_at::date
            ORDER BY created_at::date
            """, start, end));
        result.put("appointmentStatuses", jdbc.queryForList("""
            SELECT status, COUNT(*) AS count
            FROM appointments
            WHERE appointment_date BETWEEN ? AND ?
            GROUP BY status
            ORDER BY status
            """, start, end));
        result.put("encounterStatuses", jdbc.queryForList("""
            SELECT status, COUNT(*) AS count
            FROM op_visits
            WHERE visit_date BETWEEN ? AND ?
            GROUP BY status
            ORDER BY status
            """, start, end));
        result.put("consultationStatuses", jdbc.queryForList("""
            SELECT c.status, COUNT(*) AS count
            FROM consultations c
            JOIN appointments a ON a.id = c.appointment_id
            WHERE a.appointment_date BETWEEN ? AND ?
            GROUP BY c.status
            ORDER BY c.status
            """, start, end));
        result.put("doctorStats", jdbc.queryForList("""
            SELECT doc.name AS "doctorName", dep.name AS "departmentName",
                   COALESCE(ap.appointments, 0) AS appointments,
                   COALESCE(ev.encounters, 0) AS encounters,
                   COALESCE(cc.completed, 0) AS "completedConsultations"
            FROM doctors doc
            JOIN departments dep ON dep.id = doc.department_id
            LEFT JOIN (
                SELECT doctor_id, COUNT(*) AS appointments
                FROM appointments WHERE appointment_date BETWEEN ? AND ?
                GROUP BY doctor_id
            ) ap ON ap.doctor_id = doc.id
            LEFT JOIN (
                SELECT doctor_id, COUNT(*) AS encounters
                FROM op_visits WHERE visit_date BETWEEN ? AND ?
                GROUP BY doctor_id
            ) ev ON ev.doctor_id = doc.id
            LEFT JOIN (
                SELECT c.doctor_id, COUNT(*) AS completed
                FROM consultations c JOIN appointments a ON a.id = c.appointment_id
                WHERE c.status = 'Completed' AND a.appointment_date BETWEEN ? AND ?
                GROUP BY c.doctor_id
            ) cc ON cc.doctor_id = doc.id
            WHERE COALESCE(ap.appointments, 0) > 0
               OR COALESCE(ev.encounters, 0) > 0
               OR COALESCE(cc.completed, 0) > 0
            ORDER BY appointments DESC, encounters DESC, doc.name
            """, start, end, start, end, start, end));
        result.put("departmentStats", jdbc.queryForList("""
            SELECT dep.name AS "departmentName",
                   COALESCE(ap.appointments, 0) AS appointments,
                   COALESCE(ev.encounters, 0) AS encounters,
                   COALESCE(ev."patientsSeen", 0) AS "patientsSeen"
            FROM departments dep
            LEFT JOIN (
                SELECT department_id, COUNT(*) AS appointments
                FROM appointments WHERE appointment_date BETWEEN ? AND ?
                GROUP BY department_id
            ) ap ON ap.department_id = dep.id
            LEFT JOIN (
                SELECT department_id, COUNT(*) AS encounters,
                       COUNT(DISTINCT patient_id) AS "patientsSeen"
                FROM op_visits WHERE visit_date BETWEEN ? AND ?
                GROUP BY department_id
            ) ev ON ev.department_id = dep.id
            WHERE COALESCE(ap.appointments, 0) > 0 OR COALESCE(ev.encounters, 0) > 0
            ORDER BY appointments DESC, encounters DESC, dep.name
            """, start, end, start, end));
        return result;
    }

    private Object scalar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Object.class, args);
    }
}
