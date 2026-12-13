package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.TicketResponse;
import com.incubyte.ticketbooking.dto.TicketScanRequest;
import com.incubyte.ticketbooking.dto.TicketVerifyResponse;
import com.incubyte.ticketbooking.service.TicketService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/api/bookings/{id}/ticket")
    public TicketResponse getTicket(Authentication authentication, @PathVariable Long id) {
        return ticketService.getTicket(authentication.getName(), id);
    }

    @GetMapping("/api/admin/tickets/{ticketCode}")
    public TicketVerifyResponse verifyTicket(Authentication authentication,
                                             @PathVariable String ticketCode,
                                             @RequestParam(required = false) Long eventId,
                                             @RequestParam(required = false) String sig) {
        String scanner = authentication != null ? authentication.getName() : "admin";
        return ticketService.verifyTicket(ticketCode, eventId, sig, scanner);
    }

    @PostMapping("/api/admin/tickets/{ticketCode}/check-in")
    public TicketVerifyResponse checkIn(Authentication authentication,
                                        @PathVariable String ticketCode,
                                        @RequestParam(required = false) Long eventId,
                                        @RequestParam(required = false) String sig) {
        return ticketService.checkIn(authentication.getName(), ticketCode, eventId, sig);
    }

    @PostMapping("/api/admin/tickets/scan")
    public TicketVerifyResponse scanTicket(Authentication authentication,
                                           @Valid @RequestBody TicketScanRequest request) {
        return ticketService.scanTicket(authentication.getName(), request);
    }
}
