package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.EventRequest;
import com.incubyte.ticketbooking.dto.EventResponse;
import com.incubyte.ticketbooking.dto.EventStatsResponse;
import com.incubyte.ticketbooking.dto.EventUpdateRequest;
import com.incubyte.ticketbooking.dto.PageResponse;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.entity.TicketStatus;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.TicketRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class EventService {

    private static final int MAX_PAGE_SIZE = 50;

    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final TicketRepository ticketRepository;
    private final Clock clock;

    public EventService(EventRepository eventRepository, BookingRepository bookingRepository, Clock clock) {
        this(eventRepository, bookingRepository, null, clock);
    }

    @Autowired
    public EventService(EventRepository eventRepository, BookingRepository bookingRepository,
                        TicketRepository ticketRepository, Clock clock) {
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
        this.ticketRepository = ticketRepository;
        this.clock = clock;
    }

    @Transactional
    public EventResponse createEvent(EventRequest request) {
        Event event = new Event(
                request.title().trim(),
                request.description(),
                request.venue().trim(),
                request.startTime(),
                request.price(),
                request.totalSeats(),
                LocalDateTime.now(clock),
                request.category(),
                request.imageUrl());
        return EventResponse.from(eventRepository.save(event));
    }

    @Transactional
    public EventResponse updateEvent(Long eventId, EventUpdateRequest request) {
        // Lock the row so a price change and a booking never interleave half-way.
        Event event = findEventForUpdate(eventId);
        event.setTitle(request.title().trim());
        event.setDescription(request.description());
        event.setVenue(request.venue().trim());
        event.setStartTime(request.startTime());
        event.setPrice(request.price());
        if (request.category() != null) {
            event.setCategory(request.category());
        }
        if (request.imageUrl() != null) {
            event.setImageUrl(request.imageUrl());
        }
        return EventResponse.from(event);
    }

    @Transactional
    public void deleteEvent(Long eventId) {
        Event event = findEventForUpdate(eventId);
        // Bookings are business records (money, history), so an event with bookings cannot be deleted.
        if (bookingRepository.existsByEventId(eventId)) {
            throw new ConflictException("This event has bookings and cannot be deleted");
        }
        eventRepository.delete(event);
    }

    @Transactional
    public EventResponse increaseCapacity(Long eventId, int newTotalSeats) {
        Event event = findEventForUpdate(eventId);
        if (newTotalSeats <= event.getTotalSeats()) {
            throw new BadRequestException("New capacity must be greater than the current capacity of "
                    + event.getTotalSeats());
        }
        event.increaseCapacityTo(newTotalSeats);
        return EventResponse.from(event);
    }

    @Transactional(readOnly = true)
    public EventResponse getEvent(Long eventId) {
        return EventResponse.from(findEvent(eventId));
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> searchUpcomingEvents(String keyword, String venue,
                                                            String category,
                                                            LocalDateTime fromTime, LocalDateTime toTime,
                                                            BigDecimal minPrice, BigDecimal maxPrice,
                                                            int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Page must be 0 or more and size must be at least 1");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("Minimum price cannot be greater than maximum price");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), Sort.by("startTime").ascending());
        String cleanCategory = (category == null || category.isBlank() || "ALL".equalsIgnoreCase(category.trim()))
                ? null
                : category.trim();

        Page<Event> result = eventRepository.searchUpcoming(LocalDateTime.now(clock),
                toLikePattern(keyword), toLikePattern(venue), cleanCategory,
                fromTime, toTime, minPrice, maxPrice, pageable);

        List<EventResponse> content = result.getContent().stream().map(EventResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    // Preserved 8-arg overload for existing unit tests.
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> searchUpcomingEvents(String keyword, String venue,
                                                            LocalDateTime fromTime, LocalDateTime toTime,
                                                            BigDecimal minPrice, BigDecimal maxPrice,
                                                            int page, int size) {
        return searchUpcomingEvents(keyword, venue, null, fromTime, toTime, minPrice, maxPrice, page, size);
    }

    @Transactional(readOnly = true)
    public EventStatsResponse getEventStats(Long eventId) {
        Event event = findEvent(eventId);
        long ticketsSold = bookingRepository.sumQuantityByEventAndStatus(eventId, BookingStatus.CONFIRMED);
        long confirmedBookings = bookingRepository.countByEventIdAndStatus(eventId, BookingStatus.CONFIRMED);
        long cancelledBookings = bookingRepository.countByEventIdAndStatus(eventId, BookingStatus.CANCELLED);
        BigDecimal revenue = bookingRepository.sumTotalAmountByEventAndStatus(eventId, BookingStatus.CONFIRMED);
        long checkedInTickets = ticketRepository != null
                ? ticketRepository.countByEventIdAndStatus(eventId, TicketStatus.USED)
                : 0L;
        long activeTickets = ticketRepository != null
                ? ticketRepository.countByEventIdAndStatus(eventId, TicketStatus.ACTIVE)
                : 0L;
        return new EventStatsResponse(event.getId(), event.getTitle(), event.getTotalSeats(),
                event.getAvailableSeats(), ticketsSold, confirmedBookings, cancelledBookings,
                revenue, checkedInTickets, activeTickets);
    }

    // null or blank -> "%" (match everything); "rock" -> "%rock%"
    private String toLikePattern(String text) {
        if (text == null || text.isBlank()) {
            return "%";
        }
        return "%" + text.trim().toLowerCase() + "%";
    }

    private Event findEvent(Long eventId) {
        return eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id " + eventId));
    }

    private Event findEventForUpdate(Long eventId) {
        return eventRepository.findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id " + eventId));
    }
}
