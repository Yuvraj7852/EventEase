package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.TicketResponse;
import com.incubyte.ticketbooking.dto.TicketVerifyResponse;
import com.incubyte.ticketbooking.dto.TicketVerifyState;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ForbiddenOperationException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 10, 0);

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BookingAuditRepository bookingAuditRepository;

    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));
    private TicketService ticketService;
    private User user;
    private Event event;

    @BeforeEach
    void setUp() {
        ticketService = new TicketService(bookingRepository, userRepository, bookingAuditRepository,
                new TicketCodeGenerator(), clock);
        user = new User("Asha", "asha@example.com", "hash", Role.USER, NOW);
        user.setId(1L);
        event = new Event("Rock Night", "Live", "Pune", NOW.plusDays(1), new BigDecimal("500.00"), 10, NOW);
        event.setId(7L);
        lenient().when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.of(user));
    }

    @Test
    void legacyBookingGeneratesTicketCodeLazily() {
        Booking legacy = new Booking("BK-LEGACY01", user, event, 2, event.getPrice(), "k-1", NOW);
        legacy.setId(20L);
        when(bookingRepository.findById(20L)).thenReturn(Optional.of(legacy));
        when(bookingRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(legacy));

        TicketResponse ticket = ticketService.getTicket("asha@example.com", 20L);

        assertNotNull(ticket.ticketCode());
        assertTrue(ticket.ticketCode().startsWith("TK-"));
        assertEquals(25, ticket.ticketCode().length());
        assertEquals(PaymentMethod.LEGACY, ticket.paymentMethod());
    }

    @Test
    void otherUserCannotViewTicket() {
        Booking booking = Booking.confirmedFree("BK-1", user, event, 1, BigDecimal.ZERO, "k-1", NOW, "TK-ABC123");
        booking.setId(20L);
        User other = new User("Ravi", "ravi@example.com", "hash", Role.USER, NOW);
        other.setId(2L);
        when(bookingRepository.findById(20L)).thenReturn(Optional.of(booking));
        when(userRepository.findByEmail("ravi@example.com")).thenReturn(Optional.of(other));

        assertThrows(ForbiddenOperationException.class, () -> ticketService.getTicket("ravi@example.com", 20L));
    }

    @Test
    void checkInWorksOnceAndRejectsSecondAttempt() {
        Booking booking = Booking.confirmedFree("BK-1", user, event, 3, BigDecimal.ZERO, "k-1", NOW, "TK-XYZ999");
        when(bookingRepository.findByTicketCode("TK-XYZ999")).thenReturn(Optional.of(booking));
        when(bookingRepository.findByTicketCodeForUpdate("TK-XYZ999")).thenReturn(Optional.of(booking));

        assertEquals(TicketVerifyState.VALID, ticketService.verifyTicket("TK-XYZ999").state());

        TicketVerifyResponse checkedIn = ticketService.checkIn("admin@example.com", "TK-XYZ999");
        assertNotNull(checkedIn.checkedInAt());

        assertEquals(TicketVerifyState.ALREADY_USED, ticketService.verifyTicket("TK-XYZ999").state());
        assertThrows(ConflictException.class, () -> ticketService.checkIn("admin@example.com", "TK-XYZ999"));
    }

    @Test
    void unknownTicketCodesReturnUniformNotFound() {
        ResourceNotFoundException ex1 = assertThrows(ResourceNotFoundException.class,
                () -> ticketService.verifyTicket("TK-NOPE1"));
        ResourceNotFoundException ex2 = assertThrows(ResourceNotFoundException.class,
                () -> ticketService.verifyTicket("TK-NOPE2"));

        assertEquals(ex1.getMessage(), ex2.getMessage());
    }
}
