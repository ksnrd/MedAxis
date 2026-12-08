package com.medaxis.patient.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.medaxis.patient.dto.PatientCreateRequest;
import com.medaxis.patient.dto.PatientIdentityReplaceRequest;
import com.medaxis.patient.service.PatientIdentityService;
import org.springframework.security.access.prepost.PreAuthorize;
import com.medaxis.patient.entity.Patient;
import com.medaxis.patient.service.PatientService;

@RestController
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@RequestMapping("/api/patients")
public class PatientController {
    private final PatientService patientService;
    private final PatientIdentityService patientIdentityService;

    public PatientController(PatientService patientService, PatientIdentityService patientIdentityService) {
        this.patientService = patientService;
        this.patientIdentityService = patientIdentityService;
    }

    @PostMapping
    public ResponseEntity<Patient> create(@Valid @RequestBody PatientCreateRequest request) {
        Patient created = patientService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public Patient update(@PathVariable UUID id, @Valid @RequestBody PatientCreateRequest request) {
        return patientService.update(id, request);
    }

    @GetMapping
    public List<Patient> search(@RequestParam(required = false) String q) {
        return patientService.search(q);
    }

    @PutMapping("/{id}/identities")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','RECEPTIONIST')")
    public List<PatientIdentityService.IdentitySummary> replaceIdentities(
            @PathVariable UUID id, @Valid @RequestBody PatientIdentityReplaceRequest request) {
        return patientIdentityService.replace(id, request);
    }

    @GetMapping("/{id}/identities")
    @PreAuthorize("hasAnyRole('ADMINISTRATOR','RECEPTIONIST')")
    public List<PatientIdentityService.IdentitySummary> getIdentities(@PathVariable UUID id) {
        return patientIdentityService.list(id);
    }

    @GetMapping("/{id}")
    public Patient get(@PathVariable UUID id) {
        return patientService.get(id);
    }
}
