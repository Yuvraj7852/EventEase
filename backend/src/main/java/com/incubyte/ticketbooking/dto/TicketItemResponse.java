package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Ticket;
import com.incubyte.ticketbooking.entity.TicketStatus;

import java.time.LocalDateTime;

public record TicketItemResponse(
        Long ticketId,
        String ticketCode,
        int ticketNumber,
        TicketStatus status,
        LocalDateTime checkedInAt,
        String checkedInBy,
        String qrSignature) {

    public static TicketItemResponse from(Ticket ticket, String qrSignature) {
        return new TicketItemResponse(
                ticket.getId(),
                ticket.getTicketCode(),
                ticket.getTicketNumber(),
                ticket.getStatus(),
                ticket.getCheckedInAt(),
                ticket.getCheckedInBy(),
                qrSignature
        );
    }
}
