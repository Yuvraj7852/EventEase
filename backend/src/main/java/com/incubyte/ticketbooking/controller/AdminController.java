package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.AdminDashboardOverviewResponse;
import com.incubyte.ticketbooking.dto.AdminUserResponse;
import com.incubyte.ticketbooking.dto.CapacityRequest;
import com.incubyte.ticketbooking.dto.EventResponse;
import com.incubyte.ticketbooking.dto.EventStatsResponse;
import com.incubyte.ticketbooking.dto.PageResponse;
import com.incubyte.ticketbooking.dto.TicketScanLogResponse;
import com.incubyte.ticketbooking.dto.UserRoleUpdateRequest;
import com.incubyte.ticketbooking.service.AdminDashboardService;
import com.incubyte.ticketbooking.service.EventService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Everything under /api/admin is ADMIN only (see SecurityConfig, with /api/admin/tickets/** also open to STAFF).
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final EventService eventService;
    private final AdminDashboardService adminDashboardService;

    public AdminController(EventService eventService, AdminDashboardService adminDashboardService) {
        this.eventService = eventService;
        this.adminDashboardService = adminDashboardService;
    }

    @GetMapping("/events")
    public List<EventResponse> listAllEvents() {
        return adminDashboardService.listAllEventsForAdmin();
    }

    @PatchMapping("/events/{id}/capacity")
    public EventResponse increaseCapacity(@PathVariable Long id, @Valid @RequestBody CapacityRequest request) {
        return eventService.increaseCapacity(id, request.totalSeats());
    }

    @GetMapping("/events/{id}/stats")
    public EventStatsResponse getEventStats(@PathVariable Long id) {
        return eventService.getEventStats(id);
    }

    @GetMapping("/dashboard/overview")
    public AdminDashboardOverviewResponse getDashboardOverview() {
        return adminDashboardService.getOverview();
    }

    @GetMapping("/users")
    public PageResponse<AdminUserResponse> listUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminDashboardService.listUsers(page, size);
    }

    @PatchMapping("/users/{id}/role")
    public AdminUserResponse updateUserRole(Authentication authentication,
                                            @PathVariable Long id,
                                            @Valid @RequestBody UserRoleUpdateRequest request) {
        return adminDashboardService.updateUserRole(authentication.getName(), id, request.role());
    }

    @GetMapping("/scans")
    public PageResponse<TicketScanLogResponse> listScanLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminDashboardService.listScanLogs(page, size);
    }
}
