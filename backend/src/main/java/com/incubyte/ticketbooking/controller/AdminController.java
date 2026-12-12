package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.CapacityRequest;
import com.incubyte.ticketbooking.dto.EventResponse;
import com.incubyte.ticketbooking.dto.EventStatsResponse;
import com.incubyte.ticketbooking.service.EventService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Everything under /api/admin is ADMIN only (see SecurityConfig).
@RestController
@RequestMapping("/api/admin/events")
public class AdminController {

    private final EventService eventService;

    public AdminController(EventService eventService) {
        this.eventService = eventService;
    }

    @PatchMapping("/{id}/capacity")
    public EventResponse increaseCapacity(@PathVariable Long id, @Valid @RequestBody CapacityRequest request) {
        return eventService.increaseCapacity(id, request.totalSeats());
    }

    @GetMapping("/{id}/stats")
    public EventStatsResponse getEventStats(@PathVariable Long id) {
        return eventService.getEventStats(id);
    }
}
