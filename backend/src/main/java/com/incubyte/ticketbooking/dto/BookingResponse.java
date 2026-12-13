package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookingResponse(Long id, String bookingReference, Long eventId, String eventTitle,
                              LocalDateTime eventStartTime, int quantity,
                              BigDecimal pricePerTicket, BigDecimal totalAmount,
                              BookingStatus status, LocalDateTime createdAt, LocalDateTime cancelledAt,
                              PaymentMethod paymentMethod, PaymentStatus paymentStatus,
                              String utr, LocalDateTime paymentSubmittedAt, LocalDateTime paymentVerifiedAt,
                              String paymentRejectReason, LocalDateTime holdExpiresAt,
                              String ticketCode, LocalDateTime checkedInAt, String eventVenue) {

    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getBookingReference(),
                booking.getEvent().getId(),
                booking.getEvent().getTitle(),
                booking.getEvent().getStartTime(),
                booking.getQuantity(),
                booking.getPricePerTicket(),
                booking.getTotalAmount(),
                booking.getStatus(),
                booking.getCreatedAt(),
                booking.getCancelledAt(),
                booking.getPaymentMethod(),
                booking.getPaymentStatus(),
                booking.getUtr(),
                booking.getPaymentSubmittedAt(),
                booking.getPaymentVerifiedAt(),
                booking.getPaymentRejectReason(),
                booking.getHoldExpiresAt(),
                booking.getTicketCode(),
                booking.getCheckedInAt(),
                booking.getEvent().getVenue()
        );
    }
}
