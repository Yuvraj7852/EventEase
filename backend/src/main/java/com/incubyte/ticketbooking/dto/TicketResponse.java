package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record TicketResponse(
        Long bookingId,
        Long eventId,
        String ticketCode,
        String bookingReference,
        String eventTitle,
        String eventVenue,
        LocalDateTime eventStartTime,
        int quantity,
        int admits,
        String userName,
        BigDecimal amount,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        BookingStatus status,
        LocalDateTime checkedInAt,
        String checkedInBy,
        int checkedInCount,
        List<TicketItemResponse> tickets) {

    public static TicketResponse from(Booking booking, List<TicketItemResponse> tickets) {
        int checkedInCount = (int) tickets.stream().filter(t -> t.checkedInAt() != null).count();
        String primaryCode = tickets.isEmpty() ? booking.getTicketCode() : tickets.get(0).ticketCode();
        return new TicketResponse(
                booking.getId(),
                booking.getEvent().getId(),
                primaryCode,
                booking.getBookingReference(),
                booking.getEvent().getTitle(),
                booking.getEvent().getVenue(),
                booking.getEvent().getStartTime(),
                booking.getQuantity(),
                booking.getQuantity(),
                booking.getUser().getName(),
                booking.getTotalAmount(),
                booking.getPaymentMethod() == null ? PaymentMethod.LEGACY : booking.getPaymentMethod(),
                booking.getPaymentStatus() == null ? PaymentStatus.PAID : booking.getPaymentStatus(),
                booking.getStatus(),
                booking.getCheckedInAt(),
                booking.getCheckedInBy(),
                checkedInCount,
                tickets
        );
    }
}
