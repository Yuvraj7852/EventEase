package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminBookingResponse(
        Long id,
        String bookingReference,
        Long userId,
        String userName,
        String userEmail,
        Long eventId,
        String eventTitle,
        LocalDateTime eventStartTime,
        String eventVenue,
        int quantity,
        BigDecimal pricePerTicket,
        BigDecimal totalAmount,
        BookingStatus status,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        String utr,
        LocalDateTime createdAt,
        LocalDateTime cancelledAt,
        LocalDateTime paymentSubmittedAt,
        LocalDateTime paymentVerifiedAt,
        String paymentVerifiedBy,
        String paymentRejectReason,
        LocalDateTime holdExpiresAt,
        String ticketCode,
        LocalDateTime checkedInAt,
        String checkedInBy) {

    public static AdminBookingResponse from(Booking booking) {
        return new AdminBookingResponse(
                booking.getId(),
                booking.getBookingReference(),
                booking.getUser().getId(),
                booking.getUser().getName(),
                booking.getUser().getEmail(),
                booking.getEvent().getId(),
                booking.getEvent().getTitle(),
                booking.getEvent().getStartTime(),
                booking.getEvent().getVenue(),
                booking.getQuantity(),
                booking.getPricePerTicket(),
                booking.getTotalAmount(),
                booking.getStatus(),
                booking.getPaymentMethod(),
                booking.getPaymentStatus(),
                booking.getUtr(),
                booking.getCreatedAt(),
                booking.getCancelledAt(),
                booking.getPaymentSubmittedAt(),
                booking.getPaymentVerifiedAt(),
                booking.getPaymentVerifiedBy(),
                booking.getPaymentRejectReason(),
                booking.getHoldExpiresAt(),
                booking.getTicketCode(),
                booking.getCheckedInAt(),
                booking.getCheckedInBy()
        );
    }
}
