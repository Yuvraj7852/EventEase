package com.incubyte.ticketbooking.integration;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "app.payments.enabled=true",
        "app.payments.expiry-job.enabled=false"
})
class TicketIntegrationTest extends IntegrationTestBase {

    @Test
    void ticketOnlyIssuedForConfirmedAndNotAccessibleToOtherUsers() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        Event event = saveUpcomingEvent(10);

        long bookingId = bodyOf(mockMvc.perform(post("/api/bookings")
                        .header("Authorization", asha)
                        .header("Idempotency-Key", "k-t1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 2, "paymentMethod", "CASH"))))
                .andReturn()).get("id").asLong();

        // Pending booking cannot get ticket yet
        mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket").header("Authorization", asha))
                .andExpect(status().isConflict());

        // Confirm cash
        mockMvc.perform(post("/api/admin/bookings/" + bookingId + "/cash-received").header("Authorization", admin))
                .andExpect(status().isOk());

        // Other user gets 403
        mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket").header("Authorization", ravi))
                .andExpect(status().isForbidden());

        // Owner gets ticket
        String ticketCode = bodyOf(mockMvc.perform(get("/api/bookings/" + bookingId + "/ticket")
                        .header("Authorization", asha))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admits").value(2))
                .andExpect(jsonPath("$.quantity").value(2))
                .andReturn()).get("ticketCode").asText();

        // Gate verification -> VALID (does not mutate); individual QR admits 1 guest out of booking's 2 tickets
        mockMvc.perform(get("/api/admin/tickets/" + ticketCode).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("VALID"))
                .andExpect(jsonPath("$.admits").value(1))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.ticketNumber").value(1))
                .andExpect(jsonPath("$.totalTicketsInBooking").value(2));

        // First check-in succeeds
        mockMvc.perform(post("/api/admin/tickets/" + ticketCode + "/check-in").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedInAt").isNotEmpty());

        // Verify now says ALREADY_USED
        mockMvc.perform(get("/api/admin/tickets/" + ticketCode).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("ALREADY_USED"))
                .andExpect(jsonPath("$.checkedInBy").value("admin@example.com"));

        // Second check-in returns 409
        mockMvc.perform(post("/api/admin/tickets/" + ticketCode + "/check-in").header("Authorization", admin))
                .andExpect(status().isConflict());
    }

    @Test
    void verifyStatesCancelledEventOverAndUniformNotFound() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String asha = registerAndLogin("asha@example.com");

        Event upcoming = saveUpcomingEvent(10);
        long cancelledId = bodyOf(mockMvc.perform(post("/api/bookings")
                        .header("Authorization", asha)
                        .header("Idempotency-Key", "k-can")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", upcoming.getId(), "quantity", 1, "paymentMethod", "CASH"))))
                .andReturn()).get("id").asLong();
        String code1 = bodyOf(mockMvc.perform(post("/api/admin/bookings/" + cancelledId + "/cash-received")
                .header("Authorization", admin)).andReturn()).get("ticketCode").asText();
        mockMvc.perform(post("/api/bookings/" + cancelledId + "/cancel").header("Authorization", asha))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/tickets/" + code1).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("CANCELLED"));

        // Past event (> 6 hours ago) -> EVENT_OVER
        Event pastEvent = saveEvent("Past Show", "Pune", LocalDateTime.now().minusDays(1), "0.00", 10);
        User ashaUser = userRepository.findByEmail("asha@example.com").orElseThrow();
        Booking pastBooking = bookingRepository.save(Booking.confirmedFree(
                "BK-PAST0001", ashaUser, pastEvent, 1, BigDecimal.ZERO, "k-past", LocalDateTime.now().minusDays(2), "TK-PASTTICKET123456"));

        mockMvc.perform(get("/api/admin/tickets/" + pastBooking.getTicketCode()).header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("EVENT_OVER"));

        // Unknown codes return identical 404 message
        String msg1 = bodyOf(mockMvc.perform(get("/api/admin/tickets/TK-DOESNOTEXIST1").header("Authorization", admin))
                .andExpect(status().isNotFound()).andReturn()).get("message").asText();
        String msg2 = bodyOf(mockMvc.perform(get("/api/admin/tickets/INVALID").header("Authorization", admin))
                .andExpect(status().isNotFound()).andReturn()).get("message").asText();
        assertEquals(msg1, msg2);
    }

    @Test
    void legacyBookingWithNullPaymentFieldsStillGeneratesTicketLazily() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        User ashaUser = userRepository.findByEmail("asha@example.com").orElseThrow();
        Event event = saveUpcomingEvent(10);

        Booking legacy = bookingRepository.save(new Booking(
                "BK-LEGACY99", ashaUser, event, 2, new BigDecimal("500.00"), "k-legacy", LocalDateTime.now()));

        String ticketCode = bodyOf(mockMvc.perform(get("/api/bookings/" + legacy.getId() + "/ticket")
                        .header("Authorization", asha))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentMethod").value("LEGACY"))
                .andExpect(jsonPath("$.ticketCode").isNotEmpty())
                .andReturn()).get("ticketCode").asText();

        assertNotNull(bookingRepository.findById(legacy.getId()).orElseThrow().getTicketCode());
        assertEquals(ticketCode, bookingRepository.findById(legacy.getId()).orElseThrow().getTicketCode());
    }
}
