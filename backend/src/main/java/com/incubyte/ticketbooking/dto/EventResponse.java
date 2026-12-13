package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EventResponse(Long id, String title, String description, String venue,
                            LocalDateTime startTime, BigDecimal price,
                            int totalSeats, int availableSeats,
                            String category, String imageUrl) {

    public static EventResponse from(Event event) {
        return new EventResponse(event.getId(), event.getTitle(), event.getDescription(), event.getVenue(),
                event.getStartTime(), event.getPrice(), event.getTotalSeats(), event.getAvailableSeats(),
                event.getCategory(), event.getImageUrl());
    }
}
