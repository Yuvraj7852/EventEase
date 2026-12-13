package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.AdminBookingResponse;
import com.incubyte.ticketbooking.dto.PageResponse;
import com.incubyte.ticketbooking.dto.PaymentRecordResponse;
import com.incubyte.ticketbooking.dto.PaymentRejectRequest;
import com.incubyte.ticketbooking.dto.PaymentSettingsRequest;
import com.incubyte.ticketbooking.dto.PaymentSettingsResponse;
import com.incubyte.ticketbooking.dto.PendingCountResponse;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.service.PaymentService;
import com.incubyte.ticketbooking.service.PaymentSettingsService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// All endpoints under /api/admin/** require ADMIN role (see SecurityConfig).
@RestController
@RequestMapping("/api/admin")
public class AdminPaymentController {

    private final PaymentService paymentService;
    private final PaymentSettingsService paymentSettingsService;

    public AdminPaymentController(PaymentService paymentService, PaymentSettingsService paymentSettingsService) {
        this.paymentService = paymentService;
        this.paymentSettingsService = paymentSettingsService;
    }

    @GetMapping("/bookings")
    public PageResponse<AdminBookingResponse> listBookings(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return paymentService.listAdminBookings(status, paymentMethod, search, page, size);
    }

    @GetMapping("/payments")
    public PageResponse<PaymentRecordResponse> listPayments(
            @RequestParam(required = false) PaymentTransactionStatus status,
            @RequestParam(required = false) PaymentMethod paymentMethod,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return paymentService.listAdminPayments(status, paymentMethod, page, size);
    }

    @GetMapping("/bookings/pending-count")
    public PendingCountResponse getPendingCount() {
        return paymentService.getPendingCounts();
    }

    @PostMapping("/bookings/{id}/approve")
    public AdminBookingResponse approvePayment(Authentication authentication, @PathVariable Long id) {
        return paymentService.approvePayment(authentication.getName(), id);
    }

    @PostMapping("/bookings/{id}/reject")
    public AdminBookingResponse rejectPayment(Authentication authentication,
                                              @PathVariable Long id,
                                              @Valid @RequestBody PaymentRejectRequest request) {
        return paymentService.rejectPayment(authentication.getName(), id, request);
    }

    @PostMapping("/bookings/{id}/cash-received")
    public AdminBookingResponse markCashReceived(Authentication authentication, @PathVariable Long id) {
        return paymentService.markCashReceived(authentication.getName(), id);
    }

    @PostMapping("/bookings/{id}/refunded")
    public AdminBookingResponse markRefunded(Authentication authentication, @PathVariable Long id) {
        return paymentService.markRefunded(authentication.getName(), id);
    }

    @GetMapping("/settings/payment")
    public PaymentSettingsResponse getPaymentSettings() {
        return paymentSettingsService.getSettings();
    }

    @PutMapping("/settings/payment")
    public PaymentSettingsResponse updatePaymentSettings(@Valid @RequestBody PaymentSettingsRequest request) {
        return paymentSettingsService.updateSettings(request);
    }
}
