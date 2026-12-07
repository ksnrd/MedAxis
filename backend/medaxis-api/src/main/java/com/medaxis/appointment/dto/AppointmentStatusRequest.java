package com.medaxis.appointment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record AppointmentStatusRequest(
    @NotBlank
    @Pattern(regexp = "Booked|Confirmed|Checked-in|Completed|Cancelled")
    String status
) {}
