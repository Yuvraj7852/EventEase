package com.incubyte.ticketbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments", indexes = {
        @Index(name = "idx_payments_booking", columnList = "booking_id"),
        @Index(name = "idx_payments_user_created", columnList = "user_id, created_at"),
        @Index(name = "idx_payments_status", columnList = "status"),
        @Index(name = "idx_payments_utr", columnList = "utr")
})
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "payment_reference", nullable = false, unique = true, length = 40)
    private String paymentReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 10)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 20)
    private PaymentMethod paymentMethod;

    @Column(nullable = false, length = 30)
    private String provider;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentTransactionStatus status;

    @Column(name = "utr", length = 30)
    private String utr;

    @Column(name = "gateway_order_id", unique = true, length = 80)
    private String gatewayOrderId;

    @Column(name = "gateway_payment_id", unique = true, length = 80)
    private String gatewayPaymentId;

    @Column(name = "gateway_signature", length = 255)
    private String gatewaySignature;

    @Column(name = "failure_reason", length = 255)
    private String failureReason;

    @Column(name = "confirmed_by", length = 150)
    private String confirmedBy;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Payment() {
    }

    public Payment(String paymentReference, Booking booking, BigDecimal amount,
                   PaymentMethod paymentMethod, String provider,
                   PaymentTransactionStatus status, LocalDateTime now) {
        this.paymentReference = paymentReference;
        this.booking = booking;
        this.user = booking.getUser();
        this.event = booking.getEvent();
        this.amount = amount;
        this.currency = "INR";
        this.paymentMethod = paymentMethod;
        this.provider = provider;
        this.status = status;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void markPendingVerification(String utr, LocalDateTime now) {
        this.utr = utr;
        this.status = PaymentTransactionStatus.PENDING_VERIFICATION;
        this.failureReason = null;
        this.updatedAt = now;
    }

    public void attachGatewayOrder(String orderId, LocalDateTime now) {
        this.gatewayOrderId = orderId;
        this.provider = "RAZORPAY";
        this.paymentMethod = PaymentMethod.RAZORPAY;
        this.status = PaymentTransactionStatus.PENDING;
        this.updatedAt = now;
    }

    public void markSuccess(String confirmedBy, LocalDateTime now) {
        this.status = PaymentTransactionStatus.SUCCESS;
        this.confirmedBy = confirmedBy;
        this.confirmedAt = now;
        this.failureReason = null;
        this.updatedAt = now;
    }

    public void markGatewaySuccess(String gatewayPaymentId, String gatewaySignature, String confirmedBy, LocalDateTime now) {
        this.gatewayPaymentId = gatewayPaymentId;
        this.gatewaySignature = gatewaySignature;
        markSuccess(confirmedBy, now);
    }

    public void markFailed(String reason, String actor, LocalDateTime now) {
        this.status = PaymentTransactionStatus.FAILED;
        this.failureReason = reason != null && reason.length() > 255 ? reason.substring(0, 255) : reason;
        this.confirmedBy = actor;
        this.confirmedAt = now;
        this.updatedAt = now;
    }

    public void markRefunded(String adminEmail, LocalDateTime now) {
        this.status = PaymentTransactionStatus.REFUNDED;
        this.confirmedBy = adminEmail;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public Booking getBooking() {
        return booking;
    }

    public User getUser() {
        return user;
    }

    public Event getEvent() {
        return event;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getProvider() {
        return provider;
    }

    public PaymentTransactionStatus getStatus() {
        return status;
    }

    public String getUtr() {
        return utr;
    }

    public String getGatewayOrderId() {
        return gatewayOrderId;
    }

    public String getGatewayPaymentId() {
        return gatewayPaymentId;
    }

    public String getGatewaySignature() {
        return gatewaySignature;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public String getConfirmedBy() {
        return confirmedBy;
    }

    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
