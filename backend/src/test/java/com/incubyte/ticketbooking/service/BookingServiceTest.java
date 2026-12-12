package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ForbiddenOperationException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 10, 0);
    private static final String EMAIL = "asha@example.com";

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

    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));

    private BookingService bookingService;
    private User user;
    private Event event;

    @BeforeEach
    void setUp() {
        bookingService = new BookingService(bookingRepository, eventRepository, userRepository,
                bookingAuditRepository, referenceGenerator, clock);

        user = new User("Asha", EMAIL, "hash", Role.USER, NOW);
        user.setId(1L);

        // 10 seats, price 500.00, starts tomorrow.
        event = new Event("Rock Night", "Live music", "Pune", NOW.plusDays(1), new BigDecimal("500.00"), 10, NOW);
        event.setId(7L);

        lenient().when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        lenient().when(eventRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(event));
        lenient().when(referenceGenerator.generate()).thenReturn("BK-TEST000001");
        lenient().when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    // ---------- booking ----------

    @Test
    void bookingReducesSeatsAndStoresPriceSnapshot() {
        BookingResponse response = bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 3));

        assertEquals(7, event.getAvailableSeats());
        assertEquals(3, response.quantity());
        assertEquals(new BigDecimal("500.00"), response.pricePerTicket());
        assertEquals(new BigDecimal("1500.00"), response.totalAmount());
        assertEquals(BookingStatus.CONFIRMED, response.status());
        assertEquals("BK-TEST000001", response.bookingReference());
    }

    @Test
    void bookingWritesConfirmedAuditRecord() {
        bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 2));

        ArgumentCaptor<BookingAudit> captor = ArgumentCaptor.forClass(BookingAudit.class);
        verify(bookingAuditRepository).save(captor.capture());
        assertEquals(AuditAction.CONFIRMED, captor.getValue().getAction());
        assertEquals(EMAIL, captor.getValue().getPerformedBy());
    }

    @Test
    void bookingAllSeatsIsAllowed() {
        bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 10));

        assertEquals(0, event.getAvailableSeats());
    }

    @Test
    void bookingMoreThanAvailableSeatsIsRejectedAndSeatsStayTheSame() {
        assertThrows(ConflictException.class,
                () -> bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 11)));

        assertEquals(10, event.getAvailableSeats());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void bookingForStartedEventIsRejected() {
        event.setStartTime(NOW.minusMinutes(1));

        assertThrows(BadRequestException.class,
                () -> bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 1)));

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void bookingForEventStartingExactlyNowIsRejected() {
        event.setStartTime(NOW);

        assertThrows(BadRequestException.class,
                () -> bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 1)));
    }

    @Test
    void bookingForUnknownEventIsRejected() {
        when(eventRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.createBooking(EMAIL, "key-1", new BookingRequest(99L, 1)));
    }

    @Test
    void bookingWithoutIdempotencyKeyIsRejected() {
        assertThrows(BadRequestException.class,
                () -> bookingService.createBooking(EMAIL, "  ", new BookingRequest(7L, 1)));
    }

    // ---------- idempotency ----------

    @Test
    void repeatedRequestWithSameKeyReturnsFirstBookingAndTakesNoMoreSeats() {
        Booking first = new Booking("BK-FIRST00001", user, event, 2, new BigDecimal("500.00"), "key-1", NOW);
        event.reserveSeats(2);
        when(bookingRepository.findByUserIdAndIdempotencyKey(1L, "key-1")).thenReturn(Optional.of(first));

        BookingResponse response = bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 2));

        assertEquals("BK-FIRST00001", response.bookingReference());
        assertEquals(8, event.getAvailableSeats());
        verify(bookingRepository, never()).save(any());
        verify(bookingAuditRepository, never()).save(any());
    }

    @Test
    void sameKeyWithDifferentQuantityIsRejected() {
        Booking first = new Booking("BK-FIRST00001", user, event, 2, new BigDecimal("500.00"), "key-1", NOW);
        when(bookingRepository.findByUserIdAndIdempotencyKey(1L, "key-1")).thenReturn(Optional.of(first));

        assertThrows(ConflictException.class,
                () -> bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 5)));
    }

    // ---------- price snapshot ----------

    @Test
    void bookingKeepsOldPriceAfterEventPriceChanges() {
        BookingResponse response = bookingService.createBooking(EMAIL, "key-1", new BookingRequest(7L, 2));

        event.setPrice(new BigDecimal("900.00"));

        assertEquals(new BigDecimal("500.00"), response.pricePerTicket());
        assertEquals(new BigDecimal("1000.00"), response.totalAmount());
    }

    // ---------- cancellation ----------

    @Test
    void cancelRestoresSeatsAndWritesAudit() {
        Booking booking = confirmedBookingOf(user, 4);

        BookingResponse response = bookingService.cancelBooking(EMAIL, 50L);

        assertEquals(BookingStatus.CANCELLED, response.status());
        assertEquals(NOW, response.cancelledAt());
        assertEquals(10, event.getAvailableSeats());
        ArgumentCaptor<BookingAudit> captor = ArgumentCaptor.forClass(BookingAudit.class);
        verify(bookingAuditRepository).save(captor.capture());
        assertEquals(AuditAction.CANCELLED, captor.getValue().getAction());
        assertEquals(booking, captor.getValue().getBooking());
    }

    @Test
    void cancellingTwiceIsRejectedAndSeatsAreRestoredOnlyOnce() {
        confirmedBookingOf(user, 4);
        bookingService.cancelBooking(EMAIL, 50L);

        assertThrows(ConflictException.class, () -> bookingService.cancelBooking(EMAIL, 50L));

        assertEquals(10, event.getAvailableSeats());
    }

    @Test
    void cancellingAnotherUsersBookingIsRejected() {
        User other = new User("Ravi", "ravi@example.com", "hash", Role.USER, NOW);
        other.setId(2L);
        confirmedBookingOf(other, 4);

        assertThrows(ForbiddenOperationException.class, () -> bookingService.cancelBooking(EMAIL, 50L));

        assertEquals(6, event.getAvailableSeats());
    }

    @Test
    void cancellingAfterEventStartedIsRejected() {
        confirmedBookingOf(user, 4);
        event.setStartTime(NOW.minusHours(1));

        assertThrows(BadRequestException.class, () -> bookingService.cancelBooking(EMAIL, 50L));

        assertEquals(6, event.getAvailableSeats());
    }

    @Test
    void cancellingUnknownBookingIsRejected() {
        when(bookingRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> bookingService.cancelBooking(EMAIL, 404L));
    }

    // Creates a confirmed booking with id 50 and takes its seats from the event.
    private Booking confirmedBookingOf(User owner, int quantity) {
        Booking booking = new Booking("BK-EXISTING01", owner, event, quantity, event.getPrice(), "old-key", NOW);
        booking.setId(50L);
        event.reserveSeats(quantity);
        when(bookingRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(booking));
        return booking;
    }
}
