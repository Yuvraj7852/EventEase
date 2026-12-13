package com.incubyte.ticketbooking.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.repository.AppSettingRepository;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.PaymentRepository;
import com.incubyte.ticketbooking.repository.TicketRepository;
import com.incubyte.ticketbooking.repository.TicketScanLogRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Starts the whole application (controllers, security, services, database) for each test class.
// Every test begins with an empty database.
@SpringBootTest
@AutoConfigureMockMvc
abstract class IntegrationTestBase {

    protected static final String PASSWORD = "secret123";

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired
    protected UserRepository userRepository;
    @Autowired
    protected EventRepository eventRepository;
    @Autowired
    protected BookingRepository bookingRepository;
    @Autowired
    protected BookingAuditRepository bookingAuditRepository;
    @Autowired
    protected AppSettingRepository appSettingRepository;
    @Autowired
    protected PaymentRepository paymentRepository;
    @Autowired
    protected TicketRepository ticketRepository;
    @Autowired
    protected TicketScanLogRepository ticketScanLogRepository;
    @Autowired
    protected PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanDatabase() {
        ticketScanLogRepository.deleteAll();
        ticketRepository.deleteAll();
        paymentRepository.deleteAll();
        bookingAuditRepository.deleteAll();
        bookingRepository.deleteAll();
        eventRepository.deleteAll();
        userRepository.deleteAll();
        appSettingRepository.deleteAll();
    }

    protected String toJson(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    protected JsonNode bodyOf(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    // Registers a normal user through the real API and returns "Bearer <token>".
    protected String registerAndLogin(String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("name", "Test User", "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated());
        return login(email);
    }

    // Admins cannot register through the API, so the test inserts one directly.
    protected String createAdminAndLogin(String email) throws Exception {
        userRepository.save(new User("Admin", email, passwordEncoder.encode(PASSWORD), Role.ADMIN, LocalDateTime.now()));
        return login(email);
    }

    protected String login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return "Bearer " + bodyOf(result).get("token").asText();
    }

    protected Event saveEvent(String title, String venue, LocalDateTime startTime, String price, int seats) {
        return eventRepository.save(new Event(title, title + " description", venue, startTime,
                new BigDecimal(price), seats, LocalDateTime.now()));
    }

    protected Event saveUpcomingEvent(int seats) {
        return saveEvent("Rock Night", "Pune", LocalDateTime.now().plusDays(10), "500.00", seats);
    }

    protected MvcResult book(String token, String idempotencyKey, Long eventId, int quantity) throws Exception {
        return mockMvc.perform(post("/api/bookings")
                        .header("Authorization", token)
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(Map.of("eventId", eventId, "quantity", quantity))))
                .andReturn();
    }
}
