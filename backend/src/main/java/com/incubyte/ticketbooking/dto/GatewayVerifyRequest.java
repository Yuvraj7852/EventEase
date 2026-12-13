package com.incubyte.ticketbooking.dto;

import jakarta.validation.constraints.NotBlank;

public record GatewayVerifyRequest(
        @NotBlank(message = "Gateway order ID is required")
        String razorpayOrderId,
        @NotBlank(message = "Gateway payment ID is required")
        String razorpayPaymentId,
        @NotBlank(message = "Gateway signature is required")
        String razorpaySignature) {
}
