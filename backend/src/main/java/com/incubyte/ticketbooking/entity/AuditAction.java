package com.incubyte.ticketbooking.entity;

public enum AuditAction {
    CREATED,
    CONFIRMED,
    CANCELLED,
    PAYMENT_SUBMITTED,
    PAYMENT_APPROVED,
    PAYMENT_REJECTED,
    PAYMENT_FAILED,
    PAYMENT_RETRY,
    CASH_RECEIVED,
    REFUNDED,
    EXPIRED,
    CHECKED_IN
}
