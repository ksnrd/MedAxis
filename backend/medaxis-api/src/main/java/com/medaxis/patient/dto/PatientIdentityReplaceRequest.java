package com.medaxis.patient.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PatientIdentityReplaceRequest(
    @Valid @Size(max = 10) List<IdentityRecord> identities
) {
    public record IdentityRecord(
        @NotBlank @Size(max = 40) String type,
        @NotBlank @Size(max = 100) String number,
        @Size(max = 150) String authority,
        @Size(max = 255) String fileName,
        @Size(max = 100) String contentType,
        @Size(max = 2800000) String fileData
    ) {}
}
