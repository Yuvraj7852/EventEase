package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.BookingAuditResponse;
import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// All booking endpoints need a logged-in user. The user's email comes from the JWT, never from the request body,
// so a user cannot act as someone else.
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse createBooking(Authentication authentication,
                                         @RequestHeader("Idempotency-Key") String idempotencyKey,
                                         @Valid @RequestBody BookingRequest request) {
        return bookingService.createBooking(authentication.getName(), idempotencyKey, request);
    }

    @GetMapping("/me")
    public List<BookingResponse> getMyBookings(Authentication authentication) {
        return bookingService.getMyBookings(authentication.getName());
    }

    @GetMapping("/{id}")
    public BookingResponse getMyBooking(Authentication authentication, @PathVariable Long id) {
        return bookingService.getMyBooking(authentication.getName(), id);
    }

    @PostMapping("/{id}/cancel")
    public BookingResponse cancelBooking(Authentication authentication, @PathVariable Long id) {
        return bookingService.cancelBooking(authentication.getName(), id);
    }

    @GetMapping("/{id}/history")
    public List<BookingAuditResponse> getBookingHistory(Authentication authentication, @PathVariable Long id) {
        return bookingService.getBookingHistory(authentication.getName(), id);
    }
}
