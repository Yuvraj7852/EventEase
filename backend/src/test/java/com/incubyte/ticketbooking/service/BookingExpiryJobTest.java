package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingExpiryJobTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 10, 0);

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private EventRepository eventRepository;
    @Mock
    private BookingAuditRepository bookingAuditRepository;
    @Mock
    private PlatformTransactionManager transactionManager;

    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));
    private BookingExpiryJob expiryJob;
    private User user;
    private Event event;

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        expiryJob = new BookingExpiryJob(bookingRepository, eventRepository, bookingAuditRepository,
                new PaymentProperties(), clock, transactionManager);
        user = new User("Asha", "asha@example.com", "hash", Role.USER, NOW);
        user.setId(1L);
        event = new Event("Rock Night", "Live", "Pune", NOW.plusDays(1), new BigDecimal("500.00"), 10, NOW);
        event.setId(7L);
    }

    @Test
    void oneFailingBookingDoesNotStopOthersInBatch() {
        Booking bad = Booking.pending("BK-BAD", user, event, 2, event.getPrice(), "k-1", NOW.minusHours(1),
                PaymentMethod.UPI, NOW.minusMinutes(5));
        bad.setId(1L);
        Booking good = Booking.pending("BK-GOOD", user, event, 3, event.getPrice(), "k-2", NOW.minusHours(1),
                PaymentMethod.UPI, NOW.minusMinutes(5));
        good.setId(2L);
        event.reserveSeats(5);

        when(bookingRepository.findExpiredPendingBookingIds(eq(BookingStatus.PENDING), eq(NOW), any()))
                .thenReturn(List.of(1L, 2L));
        when(bookingRepository.findByIdForUpdate(1L)).thenThrow(new RuntimeException("Simulated DB error"));
        when(bookingRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(good));
        when(eventRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(event));

        int expiredCount = expiryJob.expireExpiredBookings();

        assertEquals(1, expiredCount);
        assertEquals(BookingStatus.PENDING, bad.getStatus());
        assertEquals(BookingStatus.EXPIRED, good.getStatus());
        assertEquals(8, event.getAvailableSeats());
    }
}
