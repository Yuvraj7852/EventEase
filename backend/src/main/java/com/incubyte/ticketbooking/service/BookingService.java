package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.BookingAuditResponse;
import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class BookingService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;
    private static final int MAX_REFERENCE_ATTEMPTS = 5;

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BookingAuditRepository bookingAuditRepository;
    private final BookingReferenceGenerator referenceGenerator;
    private final Clock clock;

    public BookingService(BookingRepository bookingRepository, EventRepository eventRepository,
                          UserRepository userRepository, BookingAuditRepository bookingAuditRepository,
                          BookingReferenceGenerator referenceGenerator, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.bookingAuditRepository = bookingAuditRepository;
        this.referenceGenerator = referenceGenerator;
        this.clock = clock;
    }

    /**
     * Books tickets. Everything happens in ONE transaction:
     * lock the event row -> check duplicate request -> check rules -> reduce seats -> save booking -> save audit.
     * If any step fails, the whole thing is rolled back.
     */
    @Transactional
    public BookingResponse createBooking(String userEmail, String idempotencyKey, BookingRequest request) {
        String key = validateIdempotencyKey(idempotencyKey);

        // Step 1: lock the event row FIRST. Other bookings for this event now wait in a queue.
        // (It must be the first database read so that, in MySQL, everything read afterwards is fresh.)
        Event event = eventRepository.findByIdForUpdate(request.eventId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found with id " + request.eventId()));
        User user = findUser(userEmail);

        // Step 2: idempotency. Has this user already sent this exact request?
        Optional<Booking> existing = bookingRepository.findByUserIdAndIdempotencyKey(user.getId(), key);
        if (existing.isPresent()) {
            return replayExistingBooking(existing.get(), request);
        }

        // Step 3: business rules.
        LocalDateTime now = LocalDateTime.now(clock);
        if (event.hasStarted(now)) {
            throw new BadRequestException("This event has already started. Booking is closed.");
        }
        if (request.quantity() > event.getAvailableSeats()) {
            throw new ConflictException("Not enough seats available. Only " + event.getAvailableSeats() + " left.");
        }

        // Step 4: take the seats and save the booking with the price as it is right now (price snapshot).
        event.reserveSeats(request.quantity());
        Booking booking = new Booking(newUniqueReference(), user, event, request.quantity(),
                event.getPrice(), key, now);
        Booking saved = bookingRepository.save(booking);

        // Step 5: audit record.
        String details = "Booked " + saved.getQuantity() + " ticket(s) at " + saved.getPricePerTicket() + " each";
        bookingAuditRepository.save(new BookingAudit(saved, AuditAction.CONFIRMED, user.getEmail(), details, now));

        return BookingResponse.from(saved);
    }

    /**
     * Cancels a booking and gives the seats back, exactly once.
     */
    @Transactional
    public BookingResponse cancelBooking(String userEmail, Long bookingId) {
        // Lock the booking row first: a second cancel request waits here and then sees CANCELLED.
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = findUser(userEmail);

        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenOperationException("You can only cancel your own bookings");
        }
        if (booking.isCancelled()) {
            throw new ConflictException("This booking is already cancelled");
        }

        // Lock the event row before changing its seat count.
        Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found for this booking"));

        LocalDateTime now = LocalDateTime.now(clock);
        if (event.hasStarted(now)) {
            throw new BadRequestException("This event has already started. The booking can no longer be cancelled.");
        }

        booking.cancel(now);
        event.releaseSeats(booking.getQuantity());

        String details = "Cancelled " + booking.getQuantity() + " ticket(s); seats returned to the event";
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.CANCELLED, user.getEmail(), details, now));

        return BookingResponse.from(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getMyBookings(String userEmail) {
        User user = findUser(userEmail);
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream().map(BookingResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<BookingAuditResponse> getBookingHistory(String userEmail, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = findUser(userEmail);

        boolean isOwner = booking.getUser().getId().equals(user.getId());
        boolean isAdmin = user.getRole() == Role.ADMIN;
        if (!isOwner && !isAdmin) {
            throw new ForbiddenOperationException("You can only view the history of your own bookings");
        }
        return bookingAuditRepository.findByBookingIdOrderByCreatedAtAscIdAsc(bookingId)
                .stream().map(BookingAuditResponse::from).toList();
    }

    // The same key was used before. If the request is identical, return the first booking again
    // (no new booking, no seats taken). If the request is different, the client made a mistake.
    private BookingResponse replayExistingBooking(Booking existing, BookingRequest request) {
        boolean sameEvent = existing.getEvent().getId().equals(request.eventId());
        boolean sameQuantity = existing.getQuantity() == request.quantity();
        if (!sameEvent || !sameQuantity) {
            throw new ConflictException("This Idempotency-Key was already used for a different booking request");
        }
        return BookingResponse.from(existing);
    }

    private String validateIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key header is required");
        }
        String key = idempotencyKey.trim();
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException("Idempotency-Key must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
        }
        return key;
    }

    // Collisions are extremely unlikely, but we still check, and the database column is UNIQUE as a final guard.
    private String newUniqueReference() {
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String reference = referenceGenerator.generate();
            if (!bookingRepository.existsByBookingReference(reference)) {
                return reference;
            }
        }
        throw new IllegalStateException("Could not generate a unique booking reference");
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
    }
}
