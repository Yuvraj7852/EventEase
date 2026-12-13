package com.incubyte.ticketbooking.controller;

import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.dto.GatewayOrderResponse;
import com.incubyte.ticketbooking.dto.GatewayVerifyRequest;
import com.incubyte.ticketbooking.dto.PaymentConfigResponse;
import com.incubyte.ticketbooking.dto.PaymentRecordResponse;
import com.incubyte.ticketbooking.dto.PaymentSubmitRequest;
import com.incubyte.ticketbooking.dto.SwitchPaymentMethodRequest;
import com.incubyte.ticketbooking.service.PaymentService;
import com.incubyte.ticketbooking.service.PaymentSettingsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class PaymentController {

    private final PaymentSettingsService paymentSettingsService;
    private final PaymentService paymentService;

    public PaymentController(PaymentSettingsService paymentSettingsService, PaymentService paymentService) {
        this.paymentSettingsService = paymentSettingsService;
        this.paymentService = paymentService;
    }

    @GetMapping("/api/payments/config")
    public PaymentConfigResponse getPaymentConfig() {
        return paymentSettingsService.getConfig();
    }

    @GetMapping("/api/payments/me")
    public List<PaymentRecordResponse> getMyPayments(Authentication authentication) {
        return paymentService.getMyPayments(authentication.getName());
    }

    @GetMapping("/api/bookings/{id}/payments")
    public List<PaymentRecordResponse> getBookingPayments(Authentication authentication, @PathVariable Long id) {
        return paymentService.getBookingPayments(authentication.getName(), id);
    }

    @PostMapping("/api/bookings/{id}/payment")
    public BookingResponse submitUtr(Authentication authentication,
                                     @PathVariable Long id,
                                     @Valid @RequestBody PaymentSubmitRequest request) {
        return paymentService.submitUtr(authentication.getName(), id, request);
    }

    @PostMapping("/api/bookings/{id}/payment/retry")
    public BookingResponse retryOrSwitchPayment(Authentication authentication,
                                                @PathVariable Long id,
                                                @Valid @RequestBody SwitchPaymentMethodRequest request) {
        return paymentService.switchOrRetryPayment(authentication.getName(), id, request.paymentMethod());
    }

    @PostMapping("/api/bookings/{id}/payment/gateway/order")
    public GatewayOrderResponse createGatewayOrder(Authentication authentication, @PathVariable Long id) {
        return paymentService.createGatewayOrder(authentication.getName(), id);
    }

    @PostMapping("/api/bookings/{id}/payment/gateway/verify")
    public BookingResponse verifyGatewayPayment(Authentication authentication,
                                                @PathVariable Long id,
                                                @Valid @RequestBody GatewayVerifyRequest request) {
        return paymentService.verifyGatewayPayment(authentication.getName(), id, request);
    }

    @PostMapping("/api/payments/webhook/razorpay")
    public ResponseEntity<Map<String, String>> razorpayWebhook(
            @RequestBody String rawBody,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) {
        paymentService.handleRazorpayWebhook(rawBody, signature);
        return ResponseEntity.ok(Map.of("status", "ok"));
    }
}
