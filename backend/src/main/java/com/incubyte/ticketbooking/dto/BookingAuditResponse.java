package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.BookingAudit;

import java.time.LocalDateTime;

public record BookingAuditResponse(AuditAction action, String performedBy, String details, LocalDateTime createdAt) {

    public static BookingAuditResponse from(BookingAudit audit) {
        return new BookingAuditResponse(audit.getAction(), audit.getPerformedBy(), audit.getDetails(), audit.getCreatedAt());
    }
}
