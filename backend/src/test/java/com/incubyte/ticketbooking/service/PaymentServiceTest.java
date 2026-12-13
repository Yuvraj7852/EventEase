package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.dto.PaymentRejectRequest;
import com.incubyte.ticketbooking.dto.PaymentSubmitRequest;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ForbiddenOperationException;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 10, 0);
    private static final String USER_EMAIL = "asha@example.com";
    private static final String ADMIN_EMAIL = "admin@example.com";

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private BookingAuditRepository bookingAuditRepository;
    @Mock
    private BookingReferenceGenerator referenceGenerator;
    @Mock
    private PaymentSettingsService paymentSettingsService;

    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));
    private final PaymentProperties paymentProperties = new PaymentProperties(true, "event@upi", "EventEase", 15, 24, 24, false);
    private final TicketCodeGenerator ticketCodeGenerator = new TicketCodeGenerator();

    private BookingService bookingService;
    private PaymentService paymentService;
    private User user;
    private Event paidEvent;
    private Event freeEvent;

    @BeforeEach
    void setUp() {
        bookingService = new BookingService(bookingRepository, eventRepository, userRepository,
                bookingAuditRepository, referenceGenerator, clock, paymentProperties,
                ticketCodeGenerator, paymentSettingsService);
        paymentService = new PaymentService(bookingRepository, eventRepository, userRepository,
                bookingAuditRepository, ticketCodeGenerator, paymentProperties, clock);

        user = new User("Asha", USER_EMAIL, "hash", Role.USER, NOW);
        user.setId(1L);

        paidEvent = new Event("Rock Night", "Live music", "Pune", NOW.plusDays(2), new BigDecimal("500.00"), 10, NOW);
        paidEvent.setId(7L);

        freeEvent = new Event("Open Mic", "Community", "Pune", NOW.plusDays(2), BigDecimal.ZERO, 10, NOW);
        freeEvent.setId(8L);

        lenient().when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(user));
        lenient().when(eventRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(paidEvent));
        lenient().when(eventRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(freeEvent));
        lenient().when(referenceGenerator.generate()).thenReturn("BK-PAYTEST001");
        lenient().when(paymentSettingsService.isUpiConfigured()).thenReturn(true);
        lenient().when(paymentSettingsService.isCashEnabled()).thenReturn(true);
        lenient().when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void paidEventRequiresPaymentMethodWhenFlagEnabled() {
        assertThrows(BadRequestException.class,
                () -> bookingService.createBooking(USER_EMAIL, "k-1", new BookingRequest(7L, 2)));
    }

    @Test
    void freeEventAutoConfirmsWithoutPaymentMethod() {
        BookingResponse response = bookingService.createBooking(USER_EMAIL, "k-free", new BookingRequest(8L, 2));

        assertEquals(BookingStatus.CONFIRMED, response.status());
        assertEquals(PaymentMethod.FREE, response.paymentMethod());
        assertEquals(PaymentStatus.NOT_REQUIRED, response.paymentStatus());
        assertNotNull(response.ticketCode());
        assertEquals(8, freeEvent.getAvailableSeats());
    }

    @Test
    void cashHoldIsClampedToEventStartTime() {
        paidEvent.setStartTime(NOW.plusHours(3));
        BookingResponse response = bookingService.createBooking(
                USER_EMAIL, "k-cash", new BookingRequest(7L, 2, PaymentMethod.CASH));

        assertEquals(BookingStatus.PENDING, response.status());
        assertEquals(NOW.plusHours(3), response.holdExpiresAt());
    }

    @Test
    void submitUtrRejectsInvalidFormatAndDuplicateAndNonOwner() {
        Booking booking = Booking.pending("BK-1", user, paidEvent, 2, paidEvent.getPrice(), "k-1", NOW,
                PaymentMethod.UPI, NOW.plusMinutes(15));
        booking.setId(10L);
        when(bookingRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(booking));

        assertThrows(BadRequestException.class,
                () -> paymentService.submitUtr(USER_EMAIL, 10L, new PaymentSubmitRequest("12345")));

        User other = new User("Ravi", "ravi@example.com", "hash", Role.USER, NOW);
        other.setId(2L);
        when(userRepository.findByEmail("ravi@example.com")).thenReturn(Optional.of(other));
        assertThrows(ForbiddenOperationException.class,
                () -> paymentService.submitUtr("ravi@example.com", 10L, new PaymentSubmitRequest("123456789012")));

        when(bookingRepository.existsByUtr("123456789012")).thenReturn(true);
        assertThrows(ConflictException.class,
                () -> paymentService.submitUtr(USER_EMAIL, 10L, new PaymentSubmitRequest("123456789012")));
    }

    @Test
    void approveAndRejectRespectStateTransitions() {
        Booking booking = Booking.pending("BK-1", user, paidEvent, 2, paidEvent.getPrice(), "k-1", NOW,
                PaymentMethod.UPI, NOW.plusMinutes(15));
        booking.setId(10L);
        paidEvent.reserveSeats(2);
        booking.submitUtr("123456789012", NOW, NOW.plusHours(24));
        when(bookingRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(booking));

        paymentService.approvePayment(ADMIN_EMAIL, 10L);

        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(PaymentStatus.PAID, booking.getPaymentStatus());
        assertNotNull(booking.getTicketCode());
        assertEquals(8, paidEvent.getAvailableSeats());

        assertThrows(ConflictException.class,
                () -> paymentService.rejectPayment(ADMIN_EMAIL, 10L, new PaymentRejectRequest("late")));
        assertEquals(8, paidEvent.getAvailableSeats());
    }
}
