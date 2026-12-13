package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.dto.BookingAuditResponse;
import com.incubyte.ticketbooking.dto.BookingRequest;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ForbiddenOperationException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.PaymentRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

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
    private final PaymentProperties paymentProperties;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final PaymentSettingsService paymentSettingsService;
    private final PaymentRepository paymentRepository;
    private final TicketIssuanceService ticketIssuanceService;

    // Preserved for existing unit tests when payment feature flag is off.
    public BookingService(BookingRepository bookingRepository, EventRepository eventRepository,
                          UserRepository userRepository, BookingAuditRepository bookingAuditRepository,
                          BookingReferenceGenerator referenceGenerator, Clock clock) {
        this(bookingRepository, eventRepository, userRepository, bookingAuditRepository,
                referenceGenerator, clock, new PaymentProperties(), new TicketCodeGenerator(), null, null, null);
    }

    // Preserved for existing PaymentServiceTest.
    public BookingService(BookingRepository bookingRepository, EventRepository eventRepository,
                          UserRepository userRepository, BookingAuditRepository bookingAuditRepository,
                          BookingReferenceGenerator referenceGenerator, Clock clock,
                          PaymentProperties paymentProperties, TicketCodeGenerator ticketCodeGenerator,
                          PaymentSettingsService paymentSettingsService) {
        this(bookingRepository, eventRepository, userRepository, bookingAuditRepository,
                referenceGenerator, clock, paymentProperties, ticketCodeGenerator, paymentSettingsService, null, null);
    }

    @Autowired
    public BookingService(BookingRepository bookingRepository, EventRepository eventRepository,
                          UserRepository userRepository, BookingAuditRepository bookingAuditRepository,
                          BookingReferenceGenerator referenceGenerator, Clock clock,
                          PaymentProperties paymentProperties, TicketCodeGenerator ticketCodeGenerator,
                          PaymentSettingsService paymentSettingsService,
                          PaymentRepository paymentRepository,
                          TicketIssuanceService ticketIssuanceService) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.bookingAuditRepository = bookingAuditRepository;
        this.referenceGenerator = referenceGenerator;
        this.clock = clock;
        this.paymentProperties = paymentProperties;
        this.ticketCodeGenerator = ticketCodeGenerator;
        this.paymentSettingsService = paymentSettingsService;
        this.paymentRepository = paymentRepository;
        this.ticketIssuanceService = ticketIssuanceService;
    }

    /**
     * Books tickets. Everything happens in ONE transaction:
     * lock the event row -> check duplicate request -> check rules -> reduce seats -> save booking -> save payment & audit.
     * If any step fails, the whole thing is rolled back.
     */
    @Transactional
    public BookingResponse createBooking(String userEmail, String idempotencyKey, BookingRequest request) {
        String key = validateIdempotencyKey(idempotencyKey);

        // Step 1: lock the event row FIRST. Other bookings for this event now wait in a queue.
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

        if (!paymentProperties.isEnabled()) {
            // Legacy instant-confirm behavior when payments feature flag is off.
            event.reserveSeats(request.quantity());
            Booking booking = new Booking(newUniqueReference(), user, event, request.quantity(),
                    event.getPrice(), key, now);
            Booking saved = bookingRepository.save(booking);
            if (ticketIssuanceService != null) {
                ticketIssuanceService.ensureTicketsForBooking(saved);
            }

            String details = "Booked " + saved.getQuantity() + " ticket(s) at " + saved.getPricePerTicket() + " each";
            bookingAuditRepository.save(new BookingAudit(saved, AuditAction.CONFIRMED, user.getEmail(), details, now));

            return BookingResponse.from(saved);
        }

        boolean isFreeEvent = event.getPrice().compareTo(BigDecimal.ZERO) == 0;
        if (isFreeEvent) {
            event.reserveSeats(request.quantity());
            Booking booking = Booking.confirmedFree(newUniqueReference(), user, event, request.quantity(),
                    event.getPrice(), key, now, newUniqueTicketCode());
            Booking saved = bookingRepository.save(booking);
            if (ticketIssuanceService != null) {
                ticketIssuanceService.ensureTicketsForBooking(saved);
            }
            if (paymentRepository != null) {
                Payment freePayment = new Payment(newPaymentReference(), saved, BigDecimal.ZERO,
                        PaymentMethod.FREE, "FREE", PaymentTransactionStatus.SUCCESS, now);
                freePayment.markSuccess("system", now);
                paymentRepository.save(freePayment);
            }

            String details = "Booked " + saved.getQuantity() + " free ticket(s)";
            bookingAuditRepository.save(new BookingAudit(saved, AuditAction.CONFIRMED, user.getEmail(), details, now));

            return BookingResponse.from(saved);
        }

        PaymentMethod method = validatePaidPaymentMethod(request.paymentMethod());
        LocalDateTime holdExpiresAt = computeHoldExpiresAt(method, now, event.getStartTime());

        // Step 4: take the seats and save the pending booking with the server-calculated price snapshot.
        event.reserveSeats(request.quantity());
        Booking booking = Booking.pending(newUniqueReference(), user, event, request.quantity(),
                event.getPrice(), key, now, method, holdExpiresAt);
        Booking saved = bookingRepository.save(booking);

        if (paymentRepository != null) {
            String provider = switch (method) {
                case UPI -> "MANUAL_UPI";
                case CASH -> "CASH_DESK";
                case RAZORPAY -> "RAZORPAY";
                default -> method.name();
            };
            Payment payment = new Payment(newPaymentReference(), saved, saved.getTotalAmount(),
                    method, provider, PaymentTransactionStatus.PENDING, now);
            paymentRepository.save(payment);
        }

        // Step 5: audit record.
        String details = "Reserved " + saved.getQuantity() + " ticket(s) at " + saved.getPricePerTicket()
                + " each via " + method + " (awaiting payment)";
        bookingAuditRepository.save(new BookingAudit(saved, AuditAction.CREATED, user.getEmail(), details, now));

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
        if (booking.getStatus() == BookingStatus.EXPIRED) {
            throw new ConflictException("This booking has already expired");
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
        if (ticketIssuanceService != null) {
            ticketIssuanceService.cancelTicketsForBooking(booking.getId());
        }
        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(booking.getId());
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatus.PENDING
                        || p.getStatus() == PaymentTransactionStatus.PENDING_VERIFICATION) {
                    p.markFailed("Booking cancelled by user", user.getEmail(), now);
                }
            }
        }

        String details = booking.getPaymentStatus() == PaymentStatus.REFUND_DUE
                ? "Cancelled " + booking.getQuantity() + " paid ticket(s); seats returned and manual refund due"
                : "Cancelled " + booking.getQuantity() + " ticket(s); seats returned to the event";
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
    public BookingResponse getMyBooking(String userEmail, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = findUser(userEmail);
        if (!booking.getUser().getId().equals(user.getId()) && user.getRole() != Role.ADMIN) {
            throw new ForbiddenOperationException("You can only view your own bookings");
        }
        return BookingResponse.from(booking);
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

    private PaymentMethod validatePaidPaymentMethod(PaymentMethod method) {
        if (method == null) {
            throw new BadRequestException("Payment method is required");
        }
        if (method != PaymentMethod.UPI && method != PaymentMethod.CASH && method != PaymentMethod.RAZORPAY) {
            throw new BadRequestException("Payment method must be UPI, CASH, or RAZORPAY");
        }
        if (method == PaymentMethod.UPI && paymentSettingsService != null && !paymentSettingsService.isUpiConfigured()) {
            throw new BadRequestException("UPI payments are currently unavailable. Please choose another payment method.");
        }
        if (method == PaymentMethod.CASH && paymentSettingsService != null && !paymentSettingsService.isCashEnabled()) {
            throw new BadRequestException("Cash on Booking is currently disabled by the organiser.");
        }
        if (method == PaymentMethod.RAZORPAY && !paymentProperties.isRazorpayConfigured()) {
            throw new BadRequestException("Online gateway payments are not configured on this server.");
        }
        return method;
    }

    private LocalDateTime computeHoldExpiresAt(PaymentMethod method, LocalDateTime now, LocalDateTime eventStartTime) {
        if (method == PaymentMethod.UPI || method == PaymentMethod.RAZORPAY) {
            LocalDateTime hold = now.plusMinutes(paymentProperties.getUpiHoldMinutes());
            return hold.isAfter(eventStartTime) ? eventStartTime : hold;
        }
        LocalDateTime cashDeadline = now.plusHours(paymentProperties.getCashHoldHours());
        return cashDeadline.isAfter(eventStartTime) ? eventStartTime : cashDeadline;
    }

    private BookingResponse replayExistingBooking(Booking existing, BookingRequest request) {
        boolean sameEvent = existing.getEvent().getId().equals(request.eventId());
        boolean sameQuantity = existing.getQuantity() == request.quantity();
        boolean sameMethod = !paymentProperties.isEnabled() || matchesPaymentMethod(existing, request.paymentMethod());
        if (!sameEvent || !sameQuantity || !sameMethod) {
            throw new ConflictException("This Idempotency-Key was already used for a different booking request");
        }
        return BookingResponse.from(existing);
    }

    private boolean matchesPaymentMethod(Booking existing, PaymentMethod requestedMethod) {
        if (existing.isLegacy()) {
            return requestedMethod == null;
        }
        if (existing.getPaymentMethod() == PaymentMethod.FREE) {
            return requestedMethod == null || requestedMethod == PaymentMethod.FREE;
        }
        return Objects.equals(existing.getPaymentMethod(), requestedMethod);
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

    private String newUniqueReference() {
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String reference = referenceGenerator.generate();
            if (!bookingRepository.existsByBookingReference(reference)) {
                return reference;
            }
        }
        throw new IllegalStateException("Could not generate a unique booking reference");
    }

    private String newUniqueTicketCode() {
        if (ticketIssuanceService != null) {
            return ticketIssuanceService.newUniqueTicketCode();
        }
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String code = ticketCodeGenerator.generate();
            if (!bookingRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique ticket code");
    }

    private String newPaymentReference() {
        for (int attempt = 0; attempt < MAX_REFERENCE_ATTEMPTS; attempt++) {
            String ref = "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
            if (!paymentRepository.existsByPaymentReference(ref)) {
                return ref;
            }
        }
        throw new IllegalStateException("Could not generate a unique payment reference");
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
    }
}
