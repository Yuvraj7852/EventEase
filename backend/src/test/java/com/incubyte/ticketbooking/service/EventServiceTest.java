package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.EventRequest;
import com.incubyte.ticketbooking.dto.EventResponse;
import com.incubyte.ticketbooking.dto.EventUpdateRequest;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2030, 1, 1, 10, 0);

    @Mock
    private EventRepository eventRepository;
    @Mock
    private BookingRepository bookingRepository;

    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));

    private EventService eventService;
    private Event event;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, bookingRepository, clock);
        event = new Event("Rock Night", "Live music", "Pune", NOW.plusDays(1), new BigDecimal("500.00"), 10, NOW);
        event.setId(7L);
        lenient().when(eventRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(event));
    }

    @Test
    void newEventStartsWithAllSeatsAvailable() {
        when(eventRepository.save(any(Event.class))).thenAnswer(invocation -> invocation.getArgument(0));

        EventResponse response = eventService.createEvent(new EventRequest("Jazz Evening", "Smooth jazz", "Mumbai",
                NOW.plusDays(5), new BigDecimal("750.00"), 200));

        assertEquals(200, response.totalSeats());
        assertEquals(200, response.availableSeats());
        assertEquals(new BigDecimal("750.00"), response.price());
    }

    @Test
    void updateChangesDetailsButNotSeats() {
        event.reserveSeats(4);

        EventResponse response = eventService.updateEvent(7L, new EventUpdateRequest("Rock Night 2", "Louder",
                "Delhi", NOW.plusDays(2), new BigDecimal("650.00")));

        assertEquals("Rock Night 2", response.title());
        assertEquals("Delhi", response.venue());
        assertEquals(new BigDecimal("650.00"), response.price());
        assertEquals(10, response.totalSeats());
        assertEquals(6, response.availableSeats());
    }

    @Test
    void updateUnknownEventIsRejected() {
        when(eventRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> eventService.updateEvent(99L,
                new EventUpdateRequest("x", null, "y", NOW.plusDays(2), BigDecimal.ONE)));
    }

    @Test
    void eventWithoutBookingsCanBeDeleted() {
        when(bookingRepository.existsByEventId(7L)).thenReturn(false);

        eventService.deleteEvent(7L);

        verify(eventRepository).delete(event);
    }

    @Test
    void eventWithBookingsCannotBeDeleted() {
        when(bookingRepository.existsByEventId(7L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> eventService.deleteEvent(7L));

        verify(eventRepository, never()).delete(any());
    }

    @Test
    void increasingCapacityAddsOnlyTheExtraSeatsToAvailable() {
        event.reserveSeats(8); // 2 of 10 left

        EventResponse response = eventService.increaseCapacity(7L, 15);

        assertEquals(15, response.totalSeats());
        assertEquals(7, response.availableSeats());
    }

    @Test
    void capacityCannotBeReducedOrKeptTheSame() {
        assertThrows(BadRequestException.class, () -> eventService.increaseCapacity(7L, 10));
        assertThrows(BadRequestException.class, () -> eventService.increaseCapacity(7L, 5));

        assertEquals(10, event.getTotalSeats());
        assertEquals(10, event.getAvailableSeats());
    }

    @Test
    void searchRejectsMinPriceGreaterThanMaxPrice() {
        assertThrows(BadRequestException.class, () -> eventService.searchUpcomingEvents(null, null, null, null,
                new BigDecimal("900"), new BigDecimal("100"), 0, 10));
    }
}
