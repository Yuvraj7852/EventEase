package com.incubyte.ticketbooking.dto;

import java.math.BigDecimal;

public record EventStatsResponse(Long eventId, String title, int totalSeats, int availableSeats,
                                 long ticketsSold, long confirmedBookings, long cancelledBookings,
                                 BigDecimal revenue, long checkedInTickets, long activeTickets) {

    public EventStatsResponse(Long eventId, String title, int totalSeats, int availableSeats,
                              long ticketsSold, long confirmedBookings, long cancelledBookings,
                              BigDecimal revenue) {
        this(eventId, title, totalSeats, availableSeats, ticketsSold, confirmedBookings, cancelledBookings, revenue, 0, 0);
    }
}
