package com.incubyte.ticketbooking.dto;

import jakarta.validation.constraints.NotBlank;

public record PaymentSubmitRequest(
        @NotBlank(message = "UTR is required")
        String utr) {
}
