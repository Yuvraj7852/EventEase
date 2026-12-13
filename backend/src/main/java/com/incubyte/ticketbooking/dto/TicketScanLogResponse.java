package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.TicketScanLog;

import java.time.LocalDateTime;

public record TicketScanLogResponse(
        Long id,
        Long ticketId,
        Long bookingId,
        String ticketCode,
        Long expectedEventId,
        Long actualEventId,
        String scannedBy,
        String resultState,
        String actionType,
        String details,
        LocalDateTime scannedAt) {

    public static TicketScanLogResponse from(TicketScanLog log) {
        return new TicketScanLogResponse(
                log.getId(),
                log.getTicket() != null ? log.getTicket().getId() : null,
                log.getBooking() != null ? log.getBooking().getId() : null,
                log.getTicketCode(),
                log.getExpectedEventId(),
                log.getActualEventId(),
                log.getScannedBy(),
                log.getResultState(),
                log.getActionType(),
                log.getDetails(),
                log.getScannedAt()
        );
    }
}
