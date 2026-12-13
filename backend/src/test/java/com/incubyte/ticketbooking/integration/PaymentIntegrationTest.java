package com.incubyte.ticketbooking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.service.BookingExpiryJob;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "app.payments.enabled=true",
        "app.payments.expiry-job.enabled=false"
})
class PaymentIntegrationTest extends IntegrationTestBase {

    @Autowired
    private BookingExpiryJob bookingExpiryJob;

    private void configureUpi(String admin) throws Exception {
        mockMvc.perform(put("/api/admin/settings/payment")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("upiId", "eventease@upi", "payeeName", "Stagepass Events"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.upiId").value("eventease@upi"));
    }

    private MvcResult bookWithMethod(String token, String key, Long eventId, int qty, String method) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", eventId, "quantity", qty, "paymentMethod", method))))
                .andReturn();
    }

    @Test
    void configHidesUpiUntilAdminSetsItAndValidatesUpiId() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");

        mockMvc.perform(get("/api/payments/config").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.upiEnabled").value(false));

        mockMvc.perform(put("/api/admin/settings/payment")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("upiId", "not-valid-upi", "payeeName", "Stagepass"))))
                .andExpect(status().isBadRequest());

        configureUpi(admin);

        mockMvc.perform(get("/api/payments/config").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.upiEnabled").value(true))
                .andExpect(jsonPath("$.upiId").value("eventease@upi"))
                .andExpect(jsonPath("$.payeeName").value("Stagepass Events"));
    }

    @Test
    void paidEventRequiresPaymentMethodAndFreeEventAutoConfirms() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event paid = saveUpcomingEvent(10);
        Event free = saveEvent("Free Meetup", "Pune", LocalDateTime.now().plusDays(5), "0.00", 10);

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-paid-missing")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", paid.getId(), "quantity", 2))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Payment method is required"));

        mockMvc.perform(post("/api/bookings")
                        .header("Authorization", user)
                        .header("Idempotency-Key", "k-free")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", free.getId(), "quantity", 2))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentMethod").value("FREE"))
                .andExpect(jsonPath("$.ticketCode").isNotEmpty());
    }

    @Test
    void upiHappyPathExcludesPendingFromStatsThenCountsAfterApproval() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        configureUpi(admin);
        Event event = saveUpcomingEvent(10);

        MvcResult bookRes = bookWithMethod(user, "k-upi-1", event.getId(), 3, "UPI");
        assertEquals(201, bookRes.getResponse().getStatus());
        JsonNode created = bodyOf(bookRes);
        long bookingId = created.get("id").asLong();
        assertEquals("PENDING", created.get("status").asText());
        assertEquals("UPI", created.get("paymentMethod").asText());
        assertEquals(7, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        // Pending bookings must not count as sold or revenue.
        mockMvc.perform(get("/api/admin/events/" + event.getId() + "/stats").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketsSold").value(0))
                .andExpect(jsonPath("$.confirmedBookings").value(0))
                .andExpect(jsonPath("$.revenue").value(0));

        // Submit UTR
        mockMvc.perform(post("/api/bookings/" + bookingId + "/payment")
                        .header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("utr", "123456789012"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("SUBMITTED"))
                .andExpect(jsonPath("$.utr").value("123456789012"));

        // Pending count badge
        mockMvc.perform(get("/api/admin/bookings/pending-count").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendingCount").value(1))
                .andExpect(jsonPath("$.needsActionCount").value(1));

        // Approve
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/approve").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.ticketCode").isNotEmpty());

        // Double-approve returns 409
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/approve").header("Authorization", admin))
                .andExpect(status().isConflict());

        // Stats now include it
        mockMvc.perform(get("/api/admin/events/" + event.getId() + "/stats").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketsSold").value(3))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.revenue").value(1500.00));
    }

    @Test
    void utrValidationDuplicateAndOwnershipRules() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        configureUpi(admin);
        Event event = saveUpcomingEvent(10);

        long ashaBooking = bodyOf(bookWithMethod(asha, "k-a1", event.getId(), 1, "UPI")).get("id").asLong();
        long raviBooking = bodyOf(bookWithMethod(ravi, "k-r1", event.getId(), 1, "UPI")).get("id").asLong();

        mockMvc.perform(post("/api/bookings/" + ashaBooking + "/payment")
                        .header("Authorization", asha)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("utr", "abc123"))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/bookings/" + ashaBooking + "/payment")
                        .header("Authorization", ravi)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("utr", "111122223333"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/bookings/" + ashaBooking + "/payment")
                        .header("Authorization", asha)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("utr", "111122223333"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/bookings/" + raviBooking + "/payment")
                        .header("Authorization", ravi)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("utr", "111122223333"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This UTR is already used"));
    }

    @Test
    void rejectReleasesSeatsOnceAndDoubleRejectReturns409() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(bookWithMethod(user, "k-cash", event.getId(), 4, "CASH")).get("id").asLong();
        assertEquals(6, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/reject")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("reason", "No cash received at desk"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REJECTED"))
                .andExpect(jsonPath("$.paymentRejectReason").value("No cash received at desk"));

        assertEquals(10, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/reject")
                        .header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("reason", "Second try"))))
                .andExpect(status().isConflict());

        assertEquals(10, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void cashReceivedAndCancelAfterPaymentRefundWorkflow() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(bookWithMethod(user, "k-cash-1", event.getId(), 2, "CASH")).get("id").asLong();

        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/cash-received").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.ticketCode").isNotEmpty());

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUND_DUE"));

        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/refunded").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));

        assertEquals(10, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void expiryJobExpiresTimedOutBookingsAndRestoresSeatsOnce() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(bookWithMethod(user, "k-exp", event.getId(), 4, "CASH")).get("id").asLong();
        assertEquals(6, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        Booking booking = bookingRepository.findById(bookingId).orElseThrow();
        // Force hold_expires_at into the past via native/direct update or reflection? Better: save a new expired booking directly or use JPA update.
        // We'll create an expired pending booking directly in repository to simulate expired hold cleanly.
        Booking expiredPending = Booking.pending("BK-EXPIRED1", booking.getUser(), event, 2, new BigDecimal("500.00"),
                "k-exp-2", LocalDateTime.now().minusHours(2), PaymentMethod.UPI, LocalDateTime.now().minusMinutes(5));
        Event lockedEvent = eventRepository.findById(event.getId()).orElseThrow();
        lockedEvent.reserveSeats(2);
        eventRepository.save(lockedEvent);
        Booking savedExpired = bookingRepository.save(expiredPending);

        assertEquals(4, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        int count1 = bookingExpiryJob.expireExpiredBookings();
        assertEquals(1, count1);
        assertEquals(6, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());

        Booking after = bookingRepository.findById(savedExpired.getId()).orElseThrow();
        assertEquals(BookingStatus.EXPIRED, after.getStatus());
        assertEquals(PaymentStatus.NOT_REQUIRED, after.getPaymentStatus());
        assertNotNull(after.getCancelledAt());

        // Second run must do nothing
        int count2 = bookingExpiryJob.expireExpiredBookings();
        assertEquals(0, count2);
        assertEquals(6, eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats());
    }

    @Test
    void nonAdminGets403OnAllAdminPaymentAndTicketEndpoints() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(bookWithMethod(user, "k-sec", event.getId(), 1, "CASH")).get("id").asLong();

        mockMvc.perform(get("/api/admin/bookings").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/bookings/pending-count").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/approve").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/reject").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("reason", "x"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/cash-received").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/refunded").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/settings/payment").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/admin/settings/payment").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("upiId", "a@upi", "payeeName", "A"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/tickets/TK-ANY").header("Authorization", user)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/tickets/TK-ANY/check-in").header("Authorization", user)).andExpect(status().isForbidden());
    }
}
