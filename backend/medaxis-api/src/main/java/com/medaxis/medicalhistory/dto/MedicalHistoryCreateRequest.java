package com.medaxis.medicalhistory.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MedicalHistoryCreateRequest(
    @NotBlank String historyType,
    @NotBlank @Size(max = 160) String title,
    @Size(max = 2000) String description,
    LocalDate recordedDate
) {}
