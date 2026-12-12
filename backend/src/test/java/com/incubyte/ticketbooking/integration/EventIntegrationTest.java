package com.incubyte.ticketbooking.integration;

import com.incubyte.ticketbooking.entity.Event;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventIntegrationTest extends IntegrationTestBase {

    private Map<String, Object> eventBody(String title) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("description", "A great show");
        body.put("venue", "Pune");
        body.put("startTime", LocalDateTime.now().plusDays(30).withNano(0).toString());
        body.put("price", "499.50");
        body.put("totalSeats", 100);
        return body;
    }

    // ---------- role-based access ----------

    @Test
    void adminCanCreateEvent() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");

        mockMvc.perform(post("/api/events").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(eventBody("Jazz Evening"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Jazz Evening"))
                .andExpect(jsonPath("$.price").value(499.50))
                .andExpect(jsonPath("$.totalSeats").value(100))
                .andExpect(jsonPath("$.availableSeats").value(100));
    }

    @Test
    void normalUserCannotCreateUpdateOrDeleteEvents() throws Exception {
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);

        mockMvc.perform(post("/api/events").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(eventBody("Hack"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/events/" + event.getId()).header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(eventBody("Hack"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/events/" + event.getId()).header("Authorization", user))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/admin/events/" + event.getId() + "/capacity").header("Authorization", user)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("totalSeats", 999))))
                .andExpect(status().isForbidden());

        assertEquals(1, eventRepository.count());
        assertEquals(10, eventRepository.findById(event.getId()).orElseThrow().getTotalSeats());
    }

    @Test
    void anonymousVisitorCannotCreateEvent() throws Exception {
        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(eventBody("Hack"))))
                .andExpect(status().isUnauthorized());
    }

    // ---------- validation ----------

    @Test
    void eventInThePastOrWithBadNumbersIsRejected() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        Map<String, Object> body = eventBody("Old Show");
        body.put("startTime", LocalDateTime.now().minusDays(1).withNano(0).toString());
        body.put("price", "-5");
        body.put("totalSeats", 0);

        mockMvc.perform(post("/api/events").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(body)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.length()").value(3));
    }

    // ---------- update / delete / capacity ----------

    @Test
    void adminCanUpdateAndDeleteEvent() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        Event event = saveUpcomingEvent(10);

        mockMvc.perform(put("/api/events/" + event.getId()).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(eventBody("Renamed"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed"))
                .andExpect(jsonPath("$.totalSeats").value(10));

        mockMvc.perform(delete("/api/events/" + event.getId()).header("Authorization", admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/events/" + event.getId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void eventWithBookingsCannotBeDeleted() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        assertEquals(201, book(user, "key-1", event.getId(), 1).getResponse().getStatus());

        mockMvc.perform(delete("/api/events/" + event.getId()).header("Authorization", admin))
                .andExpect(status().isConflict());

        assertTrue(eventRepository.existsById(event.getId()));
    }

    @Test
    void adminCanIncreaseCapacityAndSoldSeatsStaySold() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        assertEquals(201, book(user, "key-1", event.getId(), 4).getResponse().getStatus());

        mockMvc.perform(patch("/api/admin/events/" + event.getId() + "/capacity").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("totalSeats", 25))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalSeats").value(25))
                .andExpect(jsonPath("$.availableSeats").value(21));

        mockMvc.perform(patch("/api/admin/events/" + event.getId() + "/capacity").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content(toJson(Map.of("totalSeats", 20))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void adminStatsShowTicketsSoldAndRevenueFromConfirmedBookingsOnly() throws Exception {
        String admin = createAdminAndLogin("admin@example.com");
        String user = registerAndLogin("asha@example.com");
        Event event = saveUpcomingEvent(10);
        assertEquals(201, book(user, "key-1", event.getId(), 3).getResponse().getStatus());
        long cancelledId = bodyOf(book(user, "key-2", event.getId(), 2)).get("id").asLong();
        mockMvc.perform(post("/api/bookings/" + cancelledId + "/cancel").header("Authorization", user))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/events/" + event.getId() + "/stats").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketsSold").value(3))
                .andExpect(jsonPath("$.confirmedBookings").value(1))
                .andExpect(jsonPath("$.cancelledBookings").value(1))
                .andExpect(jsonPath("$.availableSeats").value(7))
                .andExpect(jsonPath("$.revenue").value(1500.00));
    }

    // ---------- search, filters, pagination ----------

    @Test
    void searchShowsOnlyUpcomingEventsSortedByStartTime() throws Exception {
        saveEvent("Later Show", "Pune", LocalDateTime.now().plusDays(20), "300.00", 10);
        saveEvent("Sooner Show", "Pune", LocalDateTime.now().plusDays(5), "300.00", 10);
        saveEvent("Finished Show", "Pune", LocalDateTime.now().minusDays(1), "300.00", 10);

        mockMvc.perform(get("/api/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Sooner Show"))
                .andExpect(jsonPath("$.content[1].title").value("Later Show"));
    }

    @Test
    void searchFiltersByKeywordVenuePriceAndDate() throws Exception {
        saveEvent("Rock Night", "Pune", LocalDateTime.now().plusDays(5), "500.00", 10);
        saveEvent("Jazz Evening", "Mumbai", LocalDateTime.now().plusDays(15), "1500.00", 10);
        saveEvent("Comedy Hour", "Pune", LocalDateTime.now().plusDays(40), "250.00", 10);

        mockMvc.perform(get("/api/events").param("keyword", "ROCK"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Rock Night"));

        mockMvc.perform(get("/api/events").param("venue", "pune"))
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/events").param("minPrice", "300").param("maxPrice", "1000"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Rock Night"));

        mockMvc.perform(get("/api/events")
                        .param("from", LocalDateTime.now().plusDays(10).withNano(0).toString())
                        .param("to", LocalDateTime.now().plusDays(20).withNano(0).toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].title").value("Jazz Evening"));

        mockMvc.perform(get("/api/events").param("keyword", "nothing-matches"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void searchIsPaginated() throws Exception {
        for (int i = 1; i <= 5; i++) {
            saveEvent("Show " + i, "Pune", LocalDateTime.now().plusDays(i), "100.00", 10);
        }

        mockMvc.perform(get("/api/events").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].title").value("Show 3"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));
    }

    @Test
    void searchWithBadParametersReturns400() throws Exception {
        mockMvc.perform(get("/api/events").param("minPrice", "900").param("maxPrice", "100"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/events").param("from", "not-a-date"))
                .andExpect(status().isBadRequest());
    }
}
