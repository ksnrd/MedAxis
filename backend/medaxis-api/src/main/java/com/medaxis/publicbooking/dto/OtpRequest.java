package com.medaxis.publicbooking.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
public record OtpRequest(@NotBlank @Pattern(regexp="[0-9+() -]{7,20}") String mobile,
    @Size(max=24) String mrn, @NotBlank @Size(max=80) String bookingToken) {}
