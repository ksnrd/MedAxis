package com.medaxis.appointment.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DoctorScheduleRequest(
    @NotNull UUID doctorId,
    @NotNull UUID departmentId,
    @NotNull LocalDate scheduleDate,
    @NotNull LocalTime startTime,
    @NotNull LocalTime endTime,
    @Positive int slotDurationMinutes
) {}
