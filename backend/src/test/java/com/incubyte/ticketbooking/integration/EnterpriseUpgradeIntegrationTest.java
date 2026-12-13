package com.incubyte.ticketbooking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.service.QrSignatureService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "app.payments.enabled=true",
        "app.payments.expiry-job.enabled=false",
        "app.payments.razorpay.key-id=rzp_test_key123",
        "app.payments.razorpay.key-secret=rzp_test_secret_1234567890",
        "app.payments.razorpay.webhook-secret=rzp_webhook_secret_123456"
})
class EnterpriseUpgradeIntegrationTest extends IntegrationTestBase {

    @Autowired
    private QrSignatureService qrSignatureService;

    private String createStaffAndLogin(String email) throws Exception {
        userRepository.save(new User("Gate Staff", email, passwordEncoder.encode(PASSWORD), Role.STAFF, LocalDateTime.now()));
        return login(email);
    }

    private String hmacSha256Hex(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void multiTicketBookingGeneratesIndependentQrCodesAndDeactivatesOnlyScannedTicket() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String staff = createStaffAndLogin("staff@example.com");
        String user = registerAndLogin("asha@example.com");

        Event eventA = saveUpcomingEvent(20);
        Event eventB = saveEvent("Jazz Gala", "Mumbai", LocalDateTime.now().plusDays(12), "750.00", 20);

        // Book 3 cash tickets
        long bookingId = bodyOf(mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-multi-3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", eventA.getId(), "quantity", 3, "paymentMethod", "CASH"))))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asLong();

        // Admin confirms cash received
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/cash-received").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        // Fetch individual tickets
        JsonNode ticketData = bodyOf(mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket")
                        .header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickets.length()").value(3))
                .andExpect(jsonPath("$.checkedInCount").value(0))
                .andReturn());

        String code1 = ticketData.get("tickets").get(0).get("ticketCode").asText();
        String sig1 = ticketData.get("tickets").get(0).get("qrSignature").asText();
        String code2 = ticketData.get("tickets").get(1).get("ticketCode").asText();
        String code3 = ticketData.get("tickets").get(2).get("ticketCode").asText();

        assertNotEquals(code1, code2);
        assertNotEquals(code2, code3);

        // Wrong event check does NOT consume ticket 1
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code1, "eventId", eventB.getId(), "signature", sig1, "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("WRONG_EVENT"))
                .andExpect(jsonPath("$.resultLabel").value("WRONG EVENT"));

        // Tampered QR signature returns INVALID_TICKET
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code1, "eventId", eventA.getId(), "signature", "tampered", "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("INVALID_TICKET"))
                .andExpect(jsonPath("$.resultLabel").value("INVALID TICKET"));

        // Staff scans & checks in ONLY Ticket #1 for Event A
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code1, "eventId", eventA.getId(), "signature", sig1, "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALID"))
                .andExpect(jsonPath("$.ticketNumber").value(1))
                .andExpect(jsonPath("$.checkedInBy").value("staff@example.com"));

        // Re-scanning Ticket #1 reports ALREADY_USED
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code1, "eventId", eventA.getId(), "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ALREADY_USED"))
                .andExpect(jsonPath("$.resultLabel").value("ALREADY USED"));

        // Ticket #2 and #3 are STILL VALID!
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code2, "eventId", eventA.getId(), "checkIn", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALID"))
                .andExpect(jsonPath("$.ticketNumber").value(2));

        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", code3, "eventId", eventA.getId(), "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALID"))
                .andExpect(jsonPath("$.ticketNumber").value(3));

        // User ticket endpoint shows 2 of 3 checked in (Ticket 1 & 3 USED, Ticket 2 ACTIVE)
        mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedInCount").value(2))
                .andExpect(jsonPath("$.tickets[0].status").value("USED"))
                .andExpect(jsonPath("$.tickets[1].status").value("ACTIVE"))
                .andExpect(jsonPath("$.tickets[2].status").value("USED"));

        // Unknown ticket returns INVALID_TICKET on /scan
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", "TK-DOESNOTEXIST", "checkIn", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("INVALID_TICKET"));

        // Scan logs recorded all attempts
        assertTrue(ticketScanLogRepository.count() >= 6);
    }

    @Test
    void staffCannotAccessAdminSettingsOrDashboardButCanScanTickets() throws Exception {
        String staff = createStaffAndLogin("staff@example.com");

        mockMvc.perform(get("/api/admin/dashboard/overview").header("Authorization", staff))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/settings/payment").header("Authorization", staff))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/tickets/scan")
                        .header("Authorization", staff)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("ticketCode", "TK-UNKNOWN", "checkIn", false))))
                .andExpect(status().isOk());
    }

    @Test
    void paymentSettingsToggleCashAndUpiAndRetryPaymentFlow() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        // Disable Cash and configure UPI
        mockMvc.perform(put("/api/admin/settings/payment")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "upiId", "org@okaxis",
                                "payeeName", "EventEase Org",
                                "upiEnabled", true,
                                "cashEnabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upiEnabled").value(true))
                .andExpect(jsonPath("$.cashEnabled").value(false));

        // Cash booking is rejected when cashEnabled=false
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-cash-disabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 1, "paymentMethod", "CASH"))))
                .andExpect(status().isBadRequest());

        // Re-enable Cash
        mockMvc.perform(put("/api/admin/settings/payment")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "upiId", "org@okaxis",
                                "payeeName", "EventEase Org",
                                "upiEnabled", true,
                                "cashEnabled", true))))
                .andExpect(status().isOk());

        // Book with UPI
        long bookingId = bodyOf(mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-retry-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 2, "paymentMethod", "UPI"))))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asLong();

        // Retry / switch to CASH before UTR submitted
        mockMvc.perform(post("/api/bookings/" + bookingId + "/payment/retry")
                        .header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("paymentMethod", "CASH"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMethod").value("CASH"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        // Payment history shows 2 records (1 FAILED superseded + 1 PENDING CASH)
        mockMvc.perform(get("/api/payments/me").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[1].status").value("FAILED"));
    }

    @Test
    void razorpaySignatureVerificationAndDashboardVerifiedRevenue() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        // Book 2 tickets via RAZORPAY
        long bookingId = bodyOf(mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-rzp-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 2, "paymentMethod", "RAZORPAY"))))
                .andExpect(status().isCreated())
                .andReturn()).get("id").asLong();

        // Also create a pending CASH booking (must NOT count toward verified revenue!)
        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-cash-pending")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 3, "paymentMethod", "CASH"))))
                .andExpect(status().isCreated());

        // Attach a gateway order on the payment row to test cryptographic signature verification
        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        Payment payment = paymentRepository.findFirstByBookingIdOrderByCreatedAtDesc(bookingId).orElseThrow();
        payment.attachGatewayOrder("order_test_999", LocalDateTime.now());
        paymentRepository.save(payment);

        // Invalid signature must fail (400)
        mockMvc.perform(post("/api/bookings/" + bookingId + "/payment/gateway/verify")
                        .header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "razorpayOrderId", "order_test_999",
                                "razorpayPaymentId", "pay_test_111",
                                "razorpaySignature", "bad_sig"))))
                .andExpect(status().isBadRequest());

        // Valid HMAC-SHA256 signature must succeed and issue 2 individual tickets
        String validSig = hmacSha256Hex("order_test_999|pay_test_111", "rzp_test_secret_1234567890");
        mockMvc.perform(post("/api/bookings/" + bookingId + "/payment/gateway/verify")
                        .header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of(
                                "razorpayOrderId", "order_test_999",
                                "razorpayPaymentId", "pay_test_111",
                                "razorpaySignature", validSig))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        assertEquals(2, ticketRepository.findByBookingIdOrderByTicketNumberAsc(bookingId).size());

        // Admin dashboard overview: verified revenue is ONLY 1000.00 (the 2 confirmed tickets), NOT 2500.00!
        MvcResult overviewRes = mockMvc.perform(get("/api/admin/dashboard/overview").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUsers").value(2))
                .andExpect(jsonPath("$.totalEvents").value(1))
                .andExpect(jsonPath("$.totalBookings").value(2))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.cashPendingCount").value(1))
                .andExpect(jsonPath("$.totalActiveTickets").value(2))
                .andReturn();

        JsonNode overview = bodyOf(overviewRes);
        assertEquals(0, new BigDecimal("1000.00").compareTo(overview.get("totalVerifiedRevenue").decimalValue()));
        assertEquals(0, new BigDecimal("1500.00").compareTo(overview.get("cashPendingAmount").decimalValue()));

        // Test Razorpay Webhook signature rejection & idempotent acceptance
        String webhookPayload = toJson(Map.of(
                "event", "payment.captured",
                "payload", Map.of("payment", Map.of("entity", Map.of(
                        "id", "pay_test_111",
                        "order_id", "order_test_999")))));
        mockMvc.perform(post("/api/payments/webhook/razorpay")
                        .header("X-Razorpay-Signature", "invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isForbidden());

        String validWebhookSig = hmacSha256Hex(webhookPayload, "rzp_webhook_secret_123456");
        mockMvc.perform(post("/api/payments/webhook/razorpay")
                        .header("X-Razorpay-Signature", validWebhookSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookPayload))
                .andExpect(status().isOk());

        // Admin can promote user to STAFF
        User ashaUser = userRepository.findByEmail("asha@example.com").orElseThrow();
        mockMvc.perform(patch("/api/admin/users/" + ashaUser.getId() + "/role")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("role", "STAFF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("STAFF"));
    }
}
