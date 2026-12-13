package com.incubyte.ticketbooking.dto;

import java.math.BigDecimal;

public record GatewayOrderResponse(
        String paymentReference,
        String orderId,
        String keyId,
        BigDecimal amount,
        long amountPaise,
        String currency,
        String bookingReference,
        String eventTitle,
        String customerName,
        String customerEmail) {
}
