package com.incubyte.ticketbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "bookings", uniqueConstraints = {
        // The same user cannot use the same Idempotency-Key for two different bookings.
        @UniqueConstraint(name = "uk_booking_user_idempotency_key", columnNames = {"user_id", "idempotency_key"}),
        @UniqueConstraint(name = "uk_booking_ticket_code", columnNames = {"ticket_code"}),
        @UniqueConstraint(name = "uk_booking_utr", columnNames = {"utr"})
})
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 30)
    private String bookingReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false)
    private int quantity;

    // Price snapshot: the event's price at the moment of booking.
    @Column(name = "price_per_ticket", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerTicket;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BookingStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", length = 20)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", length = 30)
    private PaymentStatus paymentStatus;

    @Column(name = "utr", length = 30)
    private String utr;

    @Column(name = "payment_submitted_at")
    private LocalDateTime paymentSubmittedAt;

    @Column(name = "payment_verified_at")
    private LocalDateTime paymentVerifiedAt;

    @Column(name = "payment_verified_by", length = 150)
    private String paymentVerifiedBy;

    @Column(name = "payment_reject_reason", length = 255)
    private String paymentRejectReason;

    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    @Column(name = "ticket_code", length = 40)
    private String ticketCode;

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    @Column(name = "checked_in_by", length = 150)
    private String checkedInBy;

    public Booking() {
    }

    public Booking(String bookingReference, User user, Event event, int quantity,
                   BigDecimal pricePerTicket, String idempotencyKey, LocalDateTime createdAt) {
        this.bookingReference = bookingReference;
        this.user = user;
        this.event = event;
        this.quantity = quantity;
        this.pricePerTicket = pricePerTicket;
        this.totalAmount = pricePerTicket.multiply(BigDecimal.valueOf(quantity));
        this.status = BookingStatus.CONFIRMED;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
    }

    public static Booking pending(String bookingReference, User user, Event event, int quantity,
                                  BigDecimal pricePerTicket, String idempotencyKey, LocalDateTime createdAt,
                                  PaymentMethod paymentMethod, LocalDateTime holdExpiresAt) {
        Booking booking = new Booking(bookingReference, user, event, quantity, pricePerTicket, idempotencyKey, createdAt);
        booking.status = BookingStatus.PENDING;
        booking.paymentMethod = paymentMethod;
        booking.paymentStatus = PaymentStatus.NOT_STARTED;
        booking.holdExpiresAt = holdExpiresAt;
        return booking;
    }

    public static Booking confirmedFree(String bookingReference, User user, Event event, int quantity,
                                        BigDecimal pricePerTicket, String idempotencyKey, LocalDateTime createdAt,
                                        String ticketCode) {
        Booking booking = new Booking(bookingReference, user, event, quantity, pricePerTicket, idempotencyKey, createdAt);
        booking.status = BookingStatus.CONFIRMED;
        booking.paymentMethod = PaymentMethod.FREE;
        booking.paymentStatus = PaymentStatus.NOT_REQUIRED;
        booking.ticketCode = ticketCode;
        return booking;
    }

    public void cancel(LocalDateTime cancelledAt) {
        if (this.status == BookingStatus.PENDING) {
            this.paymentStatus = PaymentStatus.NOT_REQUIRED;
        } else if (this.status == BookingStatus.CONFIRMED
                && this.paymentStatus == PaymentStatus.PAID
                && (this.paymentMethod == PaymentMethod.UPI
                    || this.paymentMethod == PaymentMethod.CASH
                    || this.paymentMethod == PaymentMethod.RAZORPAY)) {
            this.paymentStatus = PaymentStatus.REFUND_DUE;
        }
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
    }

    public void switchPaymentMethod(PaymentMethod newMethod, LocalDateTime newHoldExpiresAt) {
        this.paymentMethod = newMethod;
        this.paymentStatus = PaymentStatus.NOT_STARTED;
        this.utr = null;
        this.paymentSubmittedAt = null;
        this.paymentRejectReason = null;
        this.holdExpiresAt = newHoldExpiresAt;
    }

    public void submitUtr(String utr, LocalDateTime submittedAt, LocalDateTime extendedHoldExpiresAt) {
        this.utr = utr;
        this.paymentStatus = PaymentStatus.SUBMITTED;
        this.paymentSubmittedAt = submittedAt;
        this.holdExpiresAt = extendedHoldExpiresAt;
    }

    public void approvePayment(String adminEmail, LocalDateTime verifiedAt, String ticketCode) {
        this.status = BookingStatus.CONFIRMED;
        this.paymentStatus = PaymentStatus.PAID;
        this.paymentVerifiedBy = adminEmail;
        this.paymentVerifiedAt = verifiedAt;
        this.ticketCode = ticketCode;
    }

    public void markCashReceived(String adminEmail, LocalDateTime verifiedAt, String ticketCode) {
        this.status = BookingStatus.CONFIRMED;
        this.paymentStatus = PaymentStatus.PAID;
        this.paymentVerifiedBy = adminEmail;
        this.paymentVerifiedAt = verifiedAt;
        this.ticketCode = ticketCode;
    }

    public void rejectPayment(String adminEmail, LocalDateTime rejectedAt, String reason) {
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = rejectedAt;
        this.paymentStatus = PaymentStatus.REJECTED;
        this.paymentVerifiedBy = adminEmail;
        this.paymentVerifiedAt = rejectedAt;
        this.paymentRejectReason = reason;
    }

    public void expire(LocalDateTime expiredAt) {
        this.status = BookingStatus.EXPIRED;
        if (this.paymentStatus == PaymentStatus.NOT_STARTED || this.paymentStatus == PaymentStatus.SUBMITTED) {
            this.paymentStatus = PaymentStatus.NOT_REQUIRED;
        }
        this.cancelledAt = expiredAt;
    }

    public void markRefunded() {
        this.paymentStatus = PaymentStatus.REFUNDED;
    }

    public void assignTicketCodeIfMissing(String ticketCode) {
        if (this.ticketCode == null) {
            this.ticketCode = ticketCode;
        }
    }

    public void checkIn(String adminEmail, LocalDateTime checkedInAt) {
        this.checkedInAt = checkedInAt;
        this.checkedInBy = adminEmail;
    }

    public boolean isCancelled() {
        return status == BookingStatus.CANCELLED;
    }

    public boolean isLegacy() {
        return paymentMethod == null || paymentMethod == PaymentMethod.LEGACY;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBookingReference() {
        return bookingReference;
    }

    public User getUser() {
        return user;
    }

    public Event getEvent() {
        return event;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getPricePerTicket() {
        return pricePerTicket;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public BookingStatus getStatus() {
        return status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getCancelledAt() {
        return cancelledAt;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public PaymentStatus getPaymentStatus() {
        return paymentStatus;
    }

    public String getUtr() {
        return utr;
    }

    public LocalDateTime getPaymentSubmittedAt() {
        return paymentSubmittedAt;
    }

    public LocalDateTime getPaymentVerifiedAt() {
        return paymentVerifiedAt;
    }

    public String getPaymentVerifiedBy() {
        return paymentVerifiedBy;
    }

    public String getPaymentRejectReason() {
        return paymentRejectReason;
    }

    public LocalDateTime getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public String getTicketCode() {
        return ticketCode;
    }

    public LocalDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public String getCheckedInBy() {
        return checkedInBy;
    }
}
