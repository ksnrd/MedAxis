package com.medaxis.publicbooking.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
public record OtpVerifyRequest(@NotBlank @Pattern(regexp="[0-9+() -]{7,20}") String mobile,
    @NotBlank @Pattern(regexp="[0-9]{6}") String otp, @NotBlank String bookingToken) {}
