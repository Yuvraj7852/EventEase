package com.incubyte.ticketbooking.dto;

public enum TicketVerifyState {
    VALID,
    ALREADY_USED,
    INVALID_TICKET,
    WRONG_EVENT,
    CANCELLED,
    NOT_PAID,
    EVENT_OVER,
    NOT_FOUND
}
