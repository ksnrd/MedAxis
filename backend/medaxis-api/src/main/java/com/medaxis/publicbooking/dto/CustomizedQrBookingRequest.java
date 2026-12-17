package com.medaxis.publicbooking.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomizedQrBookingRequest(
    @NotBlank @Size(max=250) String patientName,
    @NotNull @Min(0) @Max(150) Integer age,
    @NotBlank @Pattern(regexp="Male|Female|Other") String gender,
    @NotBlank @Pattern(regexp="[0-9+() -]{7,20}") String mobile,
    @NotNull LocalDate appointmentDate,
    @NotNull LocalTime appointmentTime,
    @Size(max=100) String utr
) {}
