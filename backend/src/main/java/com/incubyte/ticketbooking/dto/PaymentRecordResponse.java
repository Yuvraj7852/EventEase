package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentRecordResponse(
        Long id,
        String paymentReference,
        Long bookingId,
        String bookingReference,
        Long eventId,
        String eventTitle,
        String userName,
        String userEmail,
        BigDecimal amount,
        String currency,
        PaymentMethod paymentMethod,
        String provider,
        PaymentTransactionStatus status,
        String utr,
        String gatewayOrderId,
        String gatewayPaymentId,
        String failureReason,
        String confirmedBy,
        LocalDateTime confirmedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static PaymentRecordResponse from(Payment p) {
        return new PaymentRecordResponse(
                p.getId(),
                p.getPaymentReference(),
                p.getBooking().getId(),
                p.getBooking().getBookingReference(),
                p.getEvent().getId(),
                p.getEvent().getTitle(),
                p.getUser().getName(),
                p.getUser().getEmail(),
                p.getAmount(),
                p.getCurrency(),
                p.getPaymentMethod(),
                p.getProvider(),
                p.getStatus(),
                p.getUtr(),
                p.getGatewayOrderId(),
                p.getGatewayPaymentId(),
                p.getFailureReason(),
                p.getConfirmedBy(),
                p.getConfirmedAt(),
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
