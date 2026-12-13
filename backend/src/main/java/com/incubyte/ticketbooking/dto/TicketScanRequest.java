package com.incubyte.ticketbooking.dto;

import jakarta.validation.constraints.NotBlank;

public record TicketScanRequest(
        @NotBlank(message = "Ticket code is required")
        String ticketCode,
        Long eventId,
        String signature,
        boolean checkIn) {
}
