package com.medaxis.patient.service;

import java.util.UUID;

public class PatientNotFoundException extends RuntimeException {
    public PatientNotFoundException(UUID id) {
        super("Patient not found: " + id);
    }
}
