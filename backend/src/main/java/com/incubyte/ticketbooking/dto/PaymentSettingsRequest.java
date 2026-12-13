package com.incubyte.ticketbooking.dto;

import jakarta.validation.constraints.Size;

public record PaymentSettingsRequest(
        @Size(max = 255, message = "UPI ID is too long")
        String upiId,

        @Size(max = 100, message = "Payee name must be at most 100 characters")
        String payeeName,

        Boolean upiEnabled,

        Boolean cashEnabled) {

    public PaymentSettingsRequest(String upiId, String payeeName) {
        this(upiId, payeeName, null, null);
    }
}
