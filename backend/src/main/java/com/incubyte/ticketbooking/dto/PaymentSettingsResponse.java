package com.incubyte.ticketbooking.dto;

public record PaymentSettingsResponse(
        String upiId,
        String payeeName,
        boolean upiEnabled,
        boolean cashEnabled,
        boolean gatewayConfigured) {
}
