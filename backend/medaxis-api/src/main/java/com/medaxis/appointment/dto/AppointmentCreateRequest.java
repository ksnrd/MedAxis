package com.medaxis.appointment.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record AppointmentCreateRequest(
    @NotNull UUID patientId,
    @NotNull UUID departmentId,
    @NotNull UUID doctorId,
    @NotNull LocalDate appointmentDate,
    @NotNull LocalTime appointmentTime,
    String reason
) {}
