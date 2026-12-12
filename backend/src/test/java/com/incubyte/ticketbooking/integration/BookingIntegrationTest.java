package com.incubyte.ticketbooking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.incubyte.ticketbooking.entity.Event;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingIntegrationTest extends IntegrationTestBase {

    private int availableSeats(Event event) {
        return eventRepository.findById(event.getId()).orElseThrow().getAvailableSeats();
    }

    // ---------- booking ----------

    @Test
    void userCanBookMultipleTicketsAndSeatsGoDown() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        MvcResult result = book(user, "key-1", event.getId(), 3);

        assertEquals(201, result.getResponse().getStatus());
        JsonNode body = bodyOf(result);
        assertEquals("CONFIRMED", body.get("status").asText());
        assertEquals(3, body.get("quantity").asInt());
        assertEquals(0, new BigDecimal("1500.00").compareTo(body.get("totalAmount").decimalValue()));
        assertTrue(body.get("bookingReference").asText().matches("BK-[0-9A-F]{10}"));
        assertEquals(7, availableSeats(event));
    }

    @Test
    void bookingMoreThanAvailableReturns409AndChangesNothing() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(2);

        MvcResult result = book(user, "key-1", event.getId(), 3);

        assertEquals(409, result.getResponse().getStatus());
        assertEquals(2, availableSeats(event));
        assertEquals(0, bookingRepository.count());
    }

    @Test
    void bookingAStartedEventReturns400() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event past = saveEvent("Old Show", "Pune", LocalDateTime.now().minusHours(1), "500.00", 10);

        assertEquals(400, book(user, "key-1", past.getId(), 1).getResponse().getStatus());
        assertEquals(10, availableSeats(past));
    }

    @Test
    void bookingValidationErrorsReturn400() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(100);

        assertEquals(400, book(user, "key-1", event.getId(), 0).getResponse().getStatus());
        assertEquals(400, book(user, "key-2", event.getId(), 11).getResponse().getStatus());
        mockMvc.perform(post("/api/bookings").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 1))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Missing required header: Idempotency-Key"));
        assertEquals(404, book(user, "key-3", 999999L, 1).getResponse().getStatus());
        assertEquals(100, availableSeats(event));
    }

    @Test
    void bookingWithoutLoginReturns401() throws Exception {
        Event event = saveUpcomingEvent(10);

        mockMvc.perform(post("/api/bookings").header("Idempotency-Key", "key-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", event.getId(), "quantity", 1))))
                .andExpect(status().isUnauthorized());
    }

    // ---------- idempotency ----------

    @Test
    void sameIdempotencyKeyTwiceCreatesOnlyOneBooking() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        JsonNode first = bodyOf(book(user, "double-click", event.getId(), 2));
        MvcResult retry = book(user, "double-click", event.getId(), 2);

        assertEquals(201, retry.getResponse().getStatus());
        assertEquals(first.get("id").asLong(), bodyOf(retry).get("id").asLong());
        assertEquals(first.get("bookingReference").asText(), bodyOf(retry).get("bookingReference").asText());
        assertEquals(1, bookingRepository.count());
        assertEquals(8, availableSeats(event));
        assertEquals(1, bookingAuditRepository.count());
    }

    @Test
    void sameKeyWithDifferentRequestReturns409() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        book(user, "key-1", event.getId(), 2);

        assertEquals(409, book(user, "key-1", event.getId(), 5).getResponse().getStatus());
        assertEquals(8, availableSeats(event));
    }

    @Test
    void differentKeysCreateSeparateBookingsWithDifferentReferences() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        JsonNode first = bodyOf(book(user, "key-1", event.getId(), 1));
        JsonNode second = bodyOf(book(user, "key-2", event.getId(), 1));

        assertNotEquals(first.get("bookingReference").asText(), second.get("bookingReference").asText());
        assertEquals(2, bookingRepository.count());
    }

    @Test
    void twoUsersMayUseTheSameKeyText() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        Event event = saveUpcomingEvent(10);

        assertEquals(201, book(asha, "same-text", event.getId(), 1).getResponse().getStatus());
        assertEquals(201, book(ravi, "same-text", event.getId(), 1).getResponse().getStatus());
        assertEquals(2, bookingRepository.count());
    }

    // ---------- price snapshot ----------

    @Test
    void bookingKeepsItsPriceAfterAdminChangesEventPrice() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        book(user, "key-1", event.getId(), 2);

        mockMvc.perform(put("/api/events/" + event.getId()).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("title", "Rock Night", "venue", "Pune", "price", "900.00",
                                "startTime", LocalDateTime.now().plusDays(10).withNano(0).toString()))))
                .andExpect(status().isOk());
        JsonNode newBooking = bodyOf(book(user, "key-2", event.getId(), 1));

        mockMvc.perform(get("/api/bookings/me").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.quantity == 2)].pricePerTicket").value(500.00))
                .andExpect(jsonPath("$[?(@.quantity == 2)].totalAmount").value(1000.00));
        assertEquals(0, new BigDecimal("900.00").compareTo(newBooking.get("pricePerTicket").decimalValue()));
    }

    // ---------- my bookings ----------

    @Test
    void userSeesOnlyTheirOwnBookings() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        Event event = saveUpcomingEvent(10);
        book(asha, "a-1", event.getId(), 1);
        book(asha, "a-2", event.getId(), 2);
        book(ravi, "r-1", event.getId(), 3);

        mockMvc.perform(get("/api/bookings/me").header("Authorization", asha))
                .andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/bookings/me").header("Authorization", ravi))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].quantity").value(3));
    }

    // ---------- cancellation ----------

    @Test
    void cancelRestoresSeatsExactlyOnce() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(book(user, "key-1", event.getId(), 4)).get("id").asLong();
        assertEquals(6, availableSeats(event));

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(10, availableSeats(event));

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", user))
                .andExpect(status().isConflict());
        assertEquals(10, availableSeats(event));
    }

    @Test
    void userCannotCancelAnotherUsersBooking() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(book(asha, "key-1", event.getId(), 4)).get("id").asLong();

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", ravi))
                .andExpect(status().isForbidden());

        assertEquals(6, availableSeats(event));
        assertEquals("CONFIRMED", bookingRepository.findById(bookingId).orElseThrow().getStatus().name());
    }

    @Test
    void bookingCannotBeCancelledAfterEventStarts() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(book(user, "key-1", event.getId(), 4)).get("id").asLong();

        // Time passes: the event has now started.
        Event started = eventRepository.findById(event.getId()).orElseThrow();
        started.setStartTime(LocalDateTime.now().minusMinutes(5));
        eventRepository.save(started);

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", user))
                .andExpect(status().isBadRequest());
        assertEquals(6, availableSeats(event));
    }

    @Test
    void cancelledSeatsCanBeBookedAgain() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        Event event = saveUpcomingEvent(2);
        long bookingId = bodyOf(book(asha, "key-1", event.getId(), 2)).get("id").asLong();
        assertEquals(409, book(ravi, "key-1", event.getId(), 1).getResponse().getStatus());

        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", asha))
                .andExpect(status().isOk());

        assertEquals(201, book(ravi, "key-2", event.getId(), 2).getResponse().getStatus());
        assertEquals(0, availableSeats(event));
    }

    // ---------- audit history ----------

    @Test
    void historyShowsConfirmationThenCancellationWithoutSecrets() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(book(user, "key-1", event.getId(), 2)).get("id").asLong();
        mockMvc.perform(post("/api/bookings/" + bookingId + "/cancel").header("Authorization", user))
                .andExpect(status().isOk());

        String history = mockMvc.perform(get("/api/bookings/" + bookingId + "/history").header("Authorization", user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].action").value("CONFIRMED"))
                .andExpect(jsonPath("$[1].action").value("CANCELLED"))
                .andExpect(jsonPath("$[0].performedBy").value("asha@example.com"))
                .andReturn().getResponse().getContentAsString();

        String token = user.substring("Bearer ".length());
        assertTrue(!history.contains(token) && !history.contains(PASSWORD) && !history.toLowerCase().contains("password"));
    }

    @Test
    void historyIsVisibleToOwnerAndAdminButNotOtherUsers() throws Exception {
        String asha = registerAndLogin("asha@example.com");
        String ravi = registerAndLogin("ravi@example.com");
        String admin = createAdminAndLogin("admin@example.com");
        Event event = saveUpcomingEvent(10);
        long bookingId = bodyOf(book(asha, "key-1", event.getId(), 2)).get("id").asLong();

        mockMvc.perform(get("/api/bookings/" + bookingId + "/history").header("Authorization", ravi))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bookings/" + bookingId + "/history").header("Authorization", admin))
                .andExpect(status().isOk());
    }
}
