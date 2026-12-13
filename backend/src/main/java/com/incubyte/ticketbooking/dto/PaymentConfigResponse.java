package com.incubyte.ticketbooking.dto;

public record PaymentConfigResponse(
        boolean enabled,
        boolean upiEnabled,
        String upiId,
        String payeeName,
        boolean cashEnabled,
        boolean gatewayEnabled,
        String gatewayProvider,
        String gatewayKeyId,
        String verificationMode) {
}
