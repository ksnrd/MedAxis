package com.medaxis.publicbooking.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record PublicBookingPaymentRequest(
    @NotNull @Valid PublicBookingRequest booking
) {}
