package com.medaxis.patient.service;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medaxis.patient.dto.PatientCreateRequest;
import com.medaxis.patient.entity.Patient;
import com.medaxis.patient.repository.PatientRepository;

@Service
public class PatientService {
    private final PatientRepository patientRepository;
    private final JdbcTemplate jdbcTemplate;

    public PatientService(PatientRepository patientRepository, JdbcTemplate jdbcTemplate) {
        this.patientRepository = patientRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Patient create(PatientCreateRequest request) {
        Patient patient = new Patient();
        patient.setMrn("MRN" + jdbcTemplate.queryForObject("SELECT nextval('patient_mrn_seq')", Long.class));
        patient.setFirstName(request.firstName().trim());
        patient.setMiddleName(clean(request.middleName()));
        patient.setLastName(request.lastName().trim());
        patient.setDateOfBirth(request.dateOfBirth());
        patient.setAge(request.age());
        patient.setGender(request.gender());
        patient.setBloodGroup(clean(request.bloodGroup()));
        patient.setMaritalStatus(clean(request.maritalStatus()));
        patient.setMobile(request.mobile().trim());
        patient.setEmail(clean(request.email()));
        patient.setAddress(request.address().trim());
        patient.setCountry(clean(request.country()));
        patient.setState(clean(request.state()));
        patient.setCity(clean(request.city()));
        patient.setPinCode(clean(request.pinCode()));
        patient.setPostOffice(clean(request.postOffice()));
        patient.setEmergencyContactName(clean(request.emergencyContactName()));
        patient.setEmergencyContactMobile(clean(request.emergencyContactMobile()));
        patient.setEmergencyContactRelationship(clean(request.emergencyContactRelationship()));
        return patientRepository.save(patient);
    }

    @Transactional
    public Patient update(UUID id, PatientCreateRequest request) {
        Patient patient = get(id);
        patient.setFirstName(request.firstName().trim());
        patient.setMiddleName(clean(request.middleName()));
        patient.setLastName(request.lastName().trim());
        patient.setDateOfBirth(request.dateOfBirth());
        patient.setAge(request.age());
        patient.setGender(request.gender());
        patient.setBloodGroup(clean(request.bloodGroup()));
        patient.setMaritalStatus(clean(request.maritalStatus()));
        patient.setMobile(request.mobile().trim());
        patient.setEmail(clean(request.email()));
        patient.setAddress(request.address().trim());
        patient.setCountry(clean(request.country()));
        patient.setState(clean(request.state()));
        patient.setCity(clean(request.city()));
        patient.setPinCode(clean(request.pinCode()));
        patient.setPostOffice(clean(request.postOffice()));
        patient.setEmergencyContactName(clean(request.emergencyContactName()));
        patient.setEmergencyContactMobile(clean(request.emergencyContactMobile()));
        patient.setEmergencyContactRelationship(clean(request.emergencyContactRelationship()));
        return patientRepository.save(patient);
    }

    @Transactional(readOnly = true)
    public List<Patient> search(String term) {
        if (term == null || term.isBlank()) {
            return patientRepository.findAllByOrderByCreatedAtDesc()
                    .stream().limit(100).toList();
        }
        return patientRepository.search(term.trim()).stream().limit(100).toList();
    }

    @Transactional(readOnly = true)
    public Patient get(UUID id) {
        return patientRepository.findById(id).orElseThrow(() -> new PatientNotFoundException(id));
    }

    private String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
