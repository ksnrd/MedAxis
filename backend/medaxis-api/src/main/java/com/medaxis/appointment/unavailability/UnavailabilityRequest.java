package com.medaxis.appointment.unavailability;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UnavailabilityRequest(
    @NotBlank String scopeType,
    UUID departmentId,
    UUID doctorId,
    @NotNull LocalDate startDate,
    @NotNull LocalDate endDate,
    @NotNull Boolean fullDay,
    LocalTime startTime,
    LocalTime endTime,
    @Size(max = 500) String reason
) {}
