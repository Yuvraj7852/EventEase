package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.Ticket;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TicketVerifyResponse(
        TicketVerifyState state,
        String resultLabel,
        String message,
        Long ticketId,
        String ticketCode,
        Integer ticketNumber,
        Integer totalTicketsInBooking,
        Long eventId,
        String bookingReference,
        String eventTitle,
        String eventVenue,
        LocalDateTime eventStartTime,
        int quantity,
        int admits,
        String userName,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        BookingStatus status,
        LocalDateTime checkedInAt,
        String checkedInBy) {

    public static TicketVerifyResponse from(Ticket ticket, TicketVerifyState state, String message) {
        Booking booking = ticket.getBooking();
        return new TicketVerifyResponse(
                state,
                labelFor(state),
                message,
                ticket.getId(),
                ticket.getTicketCode(),
                ticket.getTicketNumber(),
                booking.getQuantity(),
                ticket.getEvent().getId(),
                booking.getBookingReference(),
                ticket.getEvent().getTitle(),
                ticket.getEvent().getVenue(),
                ticket.getEvent().getStartTime(),
                booking.getQuantity(),
                1,
                booking.getUser().getName(),
                booking.getTotalAmount(),
                booking.getPaymentMethod() == null ? PaymentMethod.LEGACY : booking.getPaymentMethod(),
                booking.getStatus(),
                ticket.getCheckedInAt(),
                ticket.getCheckedInBy()
        );
    }

    public static TicketVerifyResponse invalid(String ticketCode, String message, TicketVerifyState state) {
        return new TicketVerifyResponse(
                state,
                labelFor(state),
                message,
                null,
                ticketCode,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                0,
                0,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

    public static String labelFor(TicketVerifyState state) {
        return switch (state) {
            case VALID -> "VALID TICKET";
            case ALREADY_USED -> "ALREADY USED";
            case INVALID_TICKET, NOT_FOUND -> "INVALID TICKET";
            case WRONG_EVENT -> "WRONG EVENT";
            case CANCELLED -> "CANCELLED TICKET";
            case NOT_PAID -> "PAYMENT PENDING";
            case EVENT_OVER -> "EVENT OVER";
        };
    }
}
