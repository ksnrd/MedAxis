package com.medaxis.publicbooking.dto;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record PublicBookingRequest(
    @NotBlank String verificationToken, @NotBlank @Size(max=80) String bookingToken,
    String mrn, @Size(max=100) String firstName, @Size(max=100) String middleName,
    @Size(max=100) String lastName, LocalDate dateOfBirth,
    @Pattern(regexp="Male|Female|Other") String gender, @Size(max=2000) String address,
    @NotNull UUID departmentId, @NotNull UUID doctorId, @NotNull LocalDate appointmentDate,
    @NotNull LocalTime appointmentTime, @Size(max=500) String reason) {}
