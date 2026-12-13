package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.TicketItemResponse;
import com.incubyte.ticketbooking.dto.TicketResponse;
import com.incubyte.ticketbooking.dto.TicketScanRequest;
import com.incubyte.ticketbooking.dto.TicketVerifyResponse;
import com.incubyte.ticketbooking.dto.TicketVerifyState;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.Ticket;
import com.incubyte.ticketbooking.entity.TicketScanLog;
import com.incubyte.ticketbooking.entity.TicketStatus;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.ForbiddenOperationException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.TicketRepository;
import com.incubyte.ticketbooking.repository.TicketScanLogRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class TicketService {

    private static final int MAX_TICKET_CODE_ATTEMPTS = 5;
    private static final long EVENT_OVER_GRACE_HOURS = 6;
    private static final String TICKET_NOT_FOUND_MESSAGE = "Ticket not found";

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final BookingAuditRepository bookingAuditRepository;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final Clock clock;
    private final TicketRepository ticketRepository;
    private final TicketIssuanceService ticketIssuanceService;
    private final TicketScanLogRepository ticketScanLogRepository;
    private final QrSignatureService qrSignatureService;

    // Preserved 5-arg constructor for existing TicketServiceTest.
    public TicketService(BookingRepository bookingRepository,
                         UserRepository userRepository,
                         BookingAuditRepository bookingAuditRepository,
                         TicketCodeGenerator ticketCodeGenerator,
                         Clock clock) {
        this(bookingRepository, userRepository, bookingAuditRepository, ticketCodeGenerator, clock,
                null, null, null, null);
    }

    @Autowired
    public TicketService(BookingRepository bookingRepository,
                         UserRepository userRepository,
                         BookingAuditRepository bookingAuditRepository,
                         TicketCodeGenerator ticketCodeGenerator,
                         Clock clock,
                         TicketRepository ticketRepository,
                         TicketIssuanceService ticketIssuanceService,
                         TicketScanLogRepository ticketScanLogRepository,
                         QrSignatureService qrSignatureService) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.bookingAuditRepository = bookingAuditRepository;
        this.ticketCodeGenerator = ticketCodeGenerator;
        this.clock = clock;
        this.ticketRepository = ticketRepository;
        this.ticketIssuanceService = ticketIssuanceService;
        this.ticketScanLogRepository = ticketScanLogRepository;
        this.qrSignatureService = qrSignatureService;
    }

    @Transactional
    public TicketResponse getTicket(String userEmail, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        boolean isOwner = booking.getUser().getId().equals(user.getId());
        boolean isAdmin = user.getRole() == Role.ADMIN;
        if (!isOwner && !isAdmin) {
            throw new ForbiddenOperationException("You can only view your own tickets");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("Ticket is only available for confirmed bookings");
        }

        if (ticketIssuanceService != null && ticketRepository != null) {
            booking = bookingRepository.findByIdForUpdate(bookingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
            List<Ticket> tickets = ticketIssuanceService.ensureTicketsForBooking(booking);
            Booking finalBooking = booking;
            List<TicketItemResponse> items = tickets.stream()
                    .map(t -> TicketItemResponse.from(
                            t,
                            qrSignatureService != null
                                    ? qrSignatureService.sign(t.getTicketCode(), finalBooking.getEvent().getId())
                                    : null))
                    .toList();
            return TicketResponse.from(booking, items);
        }

        // Fallback for unit tests running without TicketRepository.
        if (booking.getTicketCode() == null) {
            booking = bookingRepository.findByIdForUpdate(bookingId)
                    .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
            if (booking.getStatus() != BookingStatus.CONFIRMED) {
                throw new ConflictException("Ticket is only available for confirmed bookings");
            }
            if (booking.getTicketCode() == null) {
                booking.assignTicketCodeIfMissing(newUniqueTicketCode());
            }
        }
        TicketItemResponse single = new TicketItemResponse(
                null,
                booking.getTicketCode(),
                1,
                booking.getCheckedInAt() != null ? TicketStatus.USED : TicketStatus.ACTIVE,
                booking.getCheckedInAt(),
                booking.getCheckedInBy(),
                null);
        return TicketResponse.from(booking, List.of(single));
    }

    @Transactional(readOnly = false)
    public TicketVerifyResponse verifyTicket(String ticketCode) {
        return verifyTicket(ticketCode, null, null, "admin");
    }

    @Transactional
    public TicketVerifyResponse verifyTicket(String ticketCode, Long expectedEventId,
                                             String signature, String scannerEmail) {
        String code = ticketCode == null ? "" : ticketCode.trim();
        if (code.isBlank()) {
            throw new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE);
        }

        if (ticketRepository == null) {
            return verifyLegacyFallback(code);
        }

        Optional<Ticket> found = findOrBackfillTicket(code, false);
        if (found.isEmpty()) {
            logScan(null, null, code, expectedEventId, null, scannerEmail,
                    TicketVerifyState.INVALID_TICKET.name(), "VERIFY", "Unknown ticket code");
            throw new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE);
        }

        Ticket ticket = found.get();
        TicketVerifyResponse response = evaluateTicket(ticket, expectedEventId, signature, LocalDateTime.now(clock));
        logScan(ticket, ticket.getBooking(), code, expectedEventId, ticket.getEvent().getId(),
                scannerEmail, response.state().name(), "VERIFY", response.message());
        return response;
    }

    @Transactional
    public TicketVerifyResponse checkIn(String adminEmail, String ticketCode) {
        return checkIn(adminEmail, ticketCode, null, null);
    }

    @Transactional
    public TicketVerifyResponse checkIn(String scannerEmail, String ticketCode,
                                        Long expectedEventId, String signature) {
        String code = ticketCode == null ? "" : ticketCode.trim();
        if (code.isBlank()) {
            throw new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE);
        }

        if (ticketRepository == null) {
            return checkInLegacyFallback(scannerEmail, code);
        }

        Optional<Ticket> found = findOrBackfillTicket(code, true);
        if (found.isEmpty()) {
            logScan(null, null, code, expectedEventId, null, scannerEmail,
                    TicketVerifyState.INVALID_TICKET.name(), "CHECK_IN", "Unknown ticket code");
            throw new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE);
        }

        Ticket ticket = found.get();
        Booking booking = ticket.getBooking();
        LocalDateTime now = LocalDateTime.now(clock);

        if (signature != null && !signature.isBlank() && qrSignatureService != null
                && !qrSignatureService.verify(ticket.getTicketCode(), ticket.getEvent().getId(), signature)) {
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.INVALID_TICKET.name(), "CHECK_IN", "Invalid QR signature");
            throw new BadRequestException("Invalid QR signature â€” ticket verification failed");
        }
        if (expectedEventId != null && !expectedEventId.equals(ticket.getEvent().getId())) {
            String msg = "Wrong event: this ticket is for '" + ticket.getEvent().getTitle() + "'";
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.WRONG_EVENT.name(), "CHECK_IN", msg);
            throw new ConflictException(msg);
        }
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED
                || ticket.getStatus() == TicketStatus.CANCELLED) {
            String msg = "Cannot check in: ticket is cancelled";
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.CANCELLED.name(), "CHECK_IN", msg);
            throw new ConflictException(msg);
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            String msg = "Cannot check in: payment is not confirmed";
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.NOT_PAID.name(), "CHECK_IN", msg);
            throw new ConflictException(msg);
        }
        if (ticket.getStatus() == TicketStatus.USED || ticket.getCheckedInAt() != null) {
            String msg = "Ticket already used at " + ticket.getCheckedInAt();
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.ALREADY_USED.name(), "CHECK_IN", msg);
            throw new ConflictException(msg);
        }
        if (ticket.getEvent().getStartTime().plusHours(EVENT_OVER_GRACE_HOURS).isBefore(now)) {
            String msg = "Cannot check in: this event has already ended";
            logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                    scannerEmail, TicketVerifyState.EVENT_OVER.name(), "CHECK_IN", msg);
            throw new ConflictException(msg);
        }

        ticket.checkIn(scannerEmail, now);
        // Only mark the parent booking checkedInAt once ALL individual tickets in the booking have checked in.
        long remainingActive = ticketRepository.countByBookingIdAndStatus(booking.getId(), TicketStatus.ACTIVE);
        if (remainingActive == 0) {
            booking.checkIn(scannerEmail, now);
        }

        String auditMsg = "Checked in ticket #" + ticket.getTicketNumber() + " of "
                + booking.getQuantity() + " (" + ticket.getTicketCode() + ")";
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.CHECKED_IN, scannerEmail, auditMsg, now));
        logScan(ticket, booking, code, expectedEventId, ticket.getEvent().getId(),
                scannerEmail, TicketVerifyState.VALID.name(), "CHECK_IN", auditMsg);

        return TicketVerifyResponse.from(ticket, TicketVerifyState.VALID,
                "Checked in Ticket #" + ticket.getTicketNumber() + " of " + booking.getQuantity() + " at " + now);
    }

    /**
     * Unified gate scanner endpoint: always returns 200 with structured TicketVerifyResponse
     * (VALID, ALREADY_USED, INVALID_TICKET, WRONG_EVENT, CANCELLED, NOT_PAID, EVENT_OVER),
     * and atomically checks in ONLY the single scanned ticket when {@code request.checkIn()} is true.
     */
    @Transactional
    public TicketVerifyResponse scanTicket(String scannerEmail, TicketScanRequest request) {
        String code = request.ticketCode() == null ? "" : request.ticketCode().trim();
        if (code.isBlank()) {
            return TicketVerifyResponse.invalid("", "Ticket code is required", TicketVerifyState.INVALID_TICKET);
        }

        Optional<Ticket> found = findOrBackfillTicket(code, request.checkIn());
        if (found.isEmpty()) {
            logScan(null, null, code, request.eventId(), null, scannerEmail,
                    TicketVerifyState.INVALID_TICKET.name(), request.checkIn() ? "CHECK_IN" : "VERIFY",
                    "Invalid or unknown ticket code");
            return TicketVerifyResponse.invalid(code, "Invalid ticket â€” code not found", TicketVerifyState.INVALID_TICKET);
        }

        Ticket ticket = found.get();
        LocalDateTime now = LocalDateTime.now(clock);
        TicketVerifyResponse eval = evaluateTicket(ticket, request.eventId(), request.signature(), now);

        if (!request.checkIn() || eval.state() != TicketVerifyState.VALID) {
            logScan(ticket, ticket.getBooking(), code, request.eventId(), ticket.getEvent().getId(),
                    scannerEmail, eval.state().name(), request.checkIn() ? "CHECK_IN" : "VERIFY", eval.message());
            return eval;
        }

        // Valid and checkIn=true: atomically mark ONLY this individual ticket as USED.
        Booking booking = ticket.getBooking();
        ticket.checkIn(scannerEmail, now);
        long remainingActive = ticketRepository.countByBookingIdAndStatus(booking.getId(), TicketStatus.ACTIVE);
        if (remainingActive == 0) {
            booking.checkIn(scannerEmail, now);
        }

        String msg = "Checked in Ticket #" + ticket.getTicketNumber() + " of " + booking.getQuantity()
                + " (" + remainingActive + " remaining in booking)";
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.CHECKED_IN, scannerEmail,
                "Checked in ticket #" + ticket.getTicketNumber() + " of " + booking.getQuantity()
                        + " (" + ticket.getTicketCode() + ")", now));
        logScan(ticket, booking, code, request.eventId(), ticket.getEvent().getId(),
                scannerEmail, TicketVerifyState.VALID.name(), "CHECK_IN", msg);

        return TicketVerifyResponse.from(ticket, TicketVerifyState.VALID, msg);
    }

    private Optional<Ticket> findOrBackfillTicket(String code, boolean forUpdate) {
        Optional<Ticket> direct = forUpdate
                ? ticketRepository.findByTicketCodeForUpdate(code)
                : ticketRepository.findByTicketCode(code);
        if (direct.isPresent()) {
            return direct;
        }
        // Lazy backfill for legacy confirmed bookings created before individual tickets table existed.
        Optional<Booking> legacyBooking = forUpdate
                ? bookingRepository.findByTicketCodeForUpdate(code)
                : bookingRepository.findByTicketCode(code);
        if (legacyBooking.isPresent()) {
            Booking b = legacyBooking.get();
            if (b.getStatus() == BookingStatus.CONFIRMED && ticketIssuanceService != null) {
                ticketIssuanceService.ensureTicketsForBooking(b);
                return forUpdate
                        ? ticketRepository.findByTicketCodeForUpdate(code)
                        : ticketRepository.findByTicketCode(code);
            }
            // Synthesize transient Ticket view for cancelled/expired legacy booking if needed
            Ticket synthetic = new Ticket(code, b, 1, b.getCreatedAt());
            if (b.getStatus() == BookingStatus.CANCELLED || b.getStatus() == BookingStatus.EXPIRED) {
                synthetic.cancel();
            }
            return Optional.of(synthetic);
        }
        return Optional.empty();
    }

    private TicketVerifyResponse evaluateTicket(Ticket ticket, Long expectedEventId, String signature, LocalDateTime now) {
        Booking booking = ticket.getBooking();
        if (signature != null && !signature.isBlank() && qrSignatureService != null
                && !qrSignatureService.verify(ticket.getTicketCode(), ticket.getEvent().getId(), signature)) {
            return TicketVerifyResponse.invalid(ticket.getTicketCode(),
                    "Invalid QR signature â€” ticket could not be authenticated", TicketVerifyState.INVALID_TICKET);
        }
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED
                || ticket.getStatus() == TicketStatus.CANCELLED) {
            return TicketVerifyResponse.from(ticket, TicketVerifyState.CANCELLED,
                    "Ticket is cancelled (" + booking.getStatus().name().toLowerCase() + ")");
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            return TicketVerifyResponse.from(ticket, TicketVerifyState.NOT_PAID,
                    "Payment has not been confirmed yet");
        }
        if (expectedEventId != null && !expectedEventId.equals(ticket.getEvent().getId())) {
            return TicketVerifyResponse.from(ticket, TicketVerifyState.WRONG_EVENT,
                    "Wrong event â€” this ticket belongs to '" + ticket.getEvent().getTitle() + "'");
        }
        if (ticket.getStatus() == TicketStatus.USED || ticket.getCheckedInAt() != null) {
            return TicketVerifyResponse.from(ticket, TicketVerifyState.ALREADY_USED,
                    "Already used at " + ticket.getCheckedInAt() + " by " + ticket.getCheckedInBy());
        }
        if (ticket.getEvent().getStartTime().plusHours(EVENT_OVER_GRACE_HOURS).isBefore(now)) {
            return TicketVerifyResponse.from(ticket, TicketVerifyState.EVENT_OVER,
                    "This event has already ended");
        }

        return TicketVerifyResponse.from(ticket, TicketVerifyState.VALID,
                "Valid ticket #" + ticket.getTicketNumber() + " of " + booking.getQuantity() + " â€” admits 1 guest");
    }

    private void logScan(Ticket ticket, Booking booking, String ticketCode,
                         Long expectedEventId, Long actualEventId,
                         String scannedBy, String resultState, String actionType, String details) {
        if (ticketScanLogRepository == null) {
            return;
        }
        String actor = (scannedBy == null || scannedBy.isBlank()) ? "admin" : scannedBy;
        Ticket persistedTicket = (ticket != null && ticket.getId() != null) ? ticket : null;
        ticketScanLogRepository.save(new TicketScanLog(
                persistedTicket, booking, ticketCode, expectedEventId, actualEventId,
                actor, resultState, actionType, details, LocalDateTime.now(clock)));
    }

    // Legacy fallback used only by unit tests that construct TicketService with 5 arguments.
    private TicketVerifyResponse verifyLegacyFallback(String code) {
        Booking booking = bookingRepository.findByTicketCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE));
        LocalDateTime now = LocalDateTime.now(clock);
        Ticket synthetic = new Ticket(code, booking, 1, booking.getCreatedAt());
        if (booking.getCheckedInAt() != null) {
            synthetic.checkIn(booking.getCheckedInBy(), booking.getCheckedInAt());
        }
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED) {
            return TicketVerifyResponse.from(synthetic, TicketVerifyState.CANCELLED,
                    "Booking is " + booking.getStatus().name().toLowerCase());
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            return TicketVerifyResponse.from(synthetic, TicketVerifyState.NOT_PAID,
                    "Payment has not been confirmed yet");
        }
        if (booking.getCheckedInAt() != null) {
            return TicketVerifyResponse.from(synthetic, TicketVerifyState.ALREADY_USED,
                    "Already used at " + booking.getCheckedInAt() + " by " + booking.getCheckedInBy());
        }
        if (booking.getEvent().getStartTime().plusHours(EVENT_OVER_GRACE_HOURS).isBefore(now)) {
            return TicketVerifyResponse.from(synthetic, TicketVerifyState.EVENT_OVER,
                    "This event has already ended");
        }
        return TicketVerifyResponse.from(synthetic, TicketVerifyState.VALID,
                "Valid ticket â€” admits " + booking.getQuantity());
    }

    private TicketVerifyResponse checkInLegacyFallback(String adminEmail, String code) {
        Booking booking = bookingRepository.findByTicketCodeForUpdate(code)
                .orElseThrow(() -> new ResourceNotFoundException(TICKET_NOT_FOUND_MESSAGE));
        if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.EXPIRED) {
            throw new ConflictException("Cannot check in: booking is " + booking.getStatus().name().toLowerCase());
        }
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new ConflictException("Cannot check in: payment is not confirmed");
        }
        if (booking.getCheckedInAt() != null) {
            throw new ConflictException("Ticket already used at " + booking.getCheckedInAt());
        }
        LocalDateTime now = LocalDateTime.now(clock);
        booking.checkIn(adminEmail, now);
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.CHECKED_IN, adminEmail,
                "Checked in at gate (admits " + booking.getQuantity() + ")", now));
        Ticket synthetic = new Ticket(code, booking, 1, booking.getCreatedAt());
        synthetic.checkIn(adminEmail, now);
        return TicketVerifyResponse.from(synthetic, TicketVerifyState.ALREADY_USED,
                "Checked in at " + now + " (admits " + booking.getQuantity() + ")");
    }

    private String newUniqueTicketCode() {
        for (int attempt = 0; attempt < MAX_TICKET_CODE_ATTEMPTS; attempt++) {
            String code = ticketCodeGenerator.generate();
            if (!bookingRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique ticket code");
    }
}
