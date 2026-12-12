package com.incubyte.ticketbooking.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BookingRequest(
        @NotNull(message = "Event id is required")
        Long eventId,

        @NotNull(message = "Quantity is required")
        @Min(value = 1, message = "You must book at least 1 ticket")
        @Max(value = 10, message = "You can book at most 10 tickets at a time")
        Integer quantity) {
}
