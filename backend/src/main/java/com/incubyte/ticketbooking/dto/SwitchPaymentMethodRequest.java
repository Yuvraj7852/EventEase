package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record SwitchPaymentMethodRequest(
        @NotNull(message = "Payment method is required")
        PaymentMethod paymentMethod) {
}
