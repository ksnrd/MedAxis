package com.medaxis.patient.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PatientCreateRequest(
    @NotBlank @Size(max = 100) String firstName,
    @Size(max = 100) String middleName,
    @NotBlank @Size(max = 100) String lastName,
    @NotNull @PastOrPresent LocalDate dateOfBirth,
    @jakarta.validation.constraints.Min(0) @jakarta.validation.constraints.Max(150) Integer age,
    @NotBlank @Pattern(regexp = "Male|Female|Other") String gender,
    @Pattern(regexp = "A\\+|A-|B\\+|B-|AB\\+|AB-|O\\+|O-|Unknown") String bloodGroup,
    @Size(max = 20) String maritalStatus,
    @NotBlank @Pattern(regexp = "[0-9+() -]{7,20}") String mobile,
    @Email @Size(max = 254) String email,
    @NotBlank @Size(max = 2000) String address,
    @Size(max = 100) String country,
    @Size(max = 100) String state,
    @Size(max = 100) String city,
    @Size(max = 12) String pinCode,
    @Size(max = 150) String postOffice,
    @Size(max = 150) String emergencyContactName,
    @Pattern(regexp = "[0-9+() -]{7,20}") String emergencyContactMobile,
    @Size(max = 50) String emergencyContactRelationship
) {}
