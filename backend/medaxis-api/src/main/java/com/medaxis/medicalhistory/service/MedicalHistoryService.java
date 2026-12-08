package com.medaxis.medicalhistory.service;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medaxis.medicalhistory.dto.MedicalHistoryCreateRequest;
import com.medaxis.patient.repository.PatientRepository;

@Service
public class MedicalHistoryService {
    private static final Set<String> HISTORY_TYPES = Set.of(
        "Medical Condition", "Surgery", "Allergy", "Medication", "Family History", "Other"
    );

    private final JdbcTemplate jdbc;
    private final PatientRepository patients;

    public MedicalHistoryService(JdbcTemplate jdbc, PatientRepository patients) {
        this.jdbc = jdbc;
        this.patients = patients;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> list(UUID patientId) {
        requirePatient(patientId);
        return jdbc.queryForList("""
            SELECT id, patient_id AS "patientId", history_type AS "historyType",
                   title, description, recorded_date AS "recordedDate", created_at AS "createdAt"
            FROM patient_medical_history
            WHERE patient_id=?
            ORDER BY recorded_date DESC NULLS LAST, created_at DESC
            """, patientId);
    }

    @Transactional
    public Map<String, Object> create(UUID patientId, MedicalHistoryCreateRequest request) {
        requirePatient(patientId);
        String type = request.historyType().trim();
        if (!HISTORY_TYPES.contains(type)) {
            throw new IllegalArgumentException("Select a valid medical history type.");
        }
        if (request.title().trim().isEmpty()) {
            throw new IllegalArgumentException("Condition or item is required.");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO patient_medical_history
                (id, patient_id, history_type, title, description, recorded_date)
            VALUES (?, ?, ?, ?, ?, ?)
            """, id, patientId, type, request.title().trim(), clean(request.description()), request.recordedDate());
        return jdbc.queryForMap("""
            SELECT id, patient_id AS "patientId", history_type AS "historyType",
                   title, description, recorded_date AS "recordedDate", created_at AS "createdAt"
            FROM patient_medical_history WHERE id=?
            """, id);
    }

    private void requirePatient(UUID patientId) {
        if (patients.findById(patientId).isEmpty()) {
            throw new IllegalArgumentException("Patient not found.");
        }
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
