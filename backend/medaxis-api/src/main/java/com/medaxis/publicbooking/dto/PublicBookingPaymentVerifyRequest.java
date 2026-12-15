package com.medaxis.publicbooking.dto;

import jakarta.validation.constraints.NotBlank;

public record PublicBookingPaymentVerifyRequest(
    @NotBlank String orderId,
    @NotBlank String paymentId,
    @NotBlank String signature
) {}
