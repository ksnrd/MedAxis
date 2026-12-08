package com.medaxis.medicalhistory.controller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.medaxis.medicalhistory.dto.MedicalHistoryCreateRequest;
import com.medaxis.medicalhistory.service.MedicalHistoryService;

@RestController
@CrossOrigin(origins = {"https://ksnrd.github.io", "http://localhost:5500", "http://127.0.0.1:5500"})
@RequestMapping("/api/patients/{patientId}/medical-history")
public class MedicalHistoryController {
    private final MedicalHistoryService service;

    public MedicalHistoryController(MedicalHistoryService service) {
        this.service = service;
    }

    @GetMapping
    public List<Map<String, Object>> list(@PathVariable UUID patientId) {
        return service.list(patientId);
    }

    @PostMapping
    public Map<String, Object> create(
        @PathVariable UUID patientId,
        @Valid @RequestBody MedicalHistoryCreateRequest request
    ) {
        return service.create(patientId, request);
    }
}
