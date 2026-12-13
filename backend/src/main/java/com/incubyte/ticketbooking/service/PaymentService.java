package com.incubyte.ticketbooking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.dto.AdminBookingResponse;
import com.incubyte.ticketbooking.dto.BookingResponse;
import com.incubyte.ticketbooking.dto.GatewayOrderResponse;
import com.incubyte.ticketbooking.dto.GatewayVerifyRequest;
import com.incubyte.ticketbooking.dto.PageResponse;
import com.incubyte.ticketbooking.dto.PaymentRecordResponse;
import com.incubyte.ticketbooking.dto.PaymentRejectRequest;
import com.incubyte.ticketbooking.dto.PaymentSubmitRequest;
import com.incubyte.ticketbooking.dto.PendingCountResponse;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.entity.Ticket;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final Pattern UTR_PATTERN = Pattern.compile("^[0-9]{12}$");
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_TICKET_CODE_ATTEMPTS = 5;

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BookingAuditRepository bookingAuditRepository;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final PaymentProperties paymentProperties;
    private final Clock clock;
    private final PaymentRepository paymentRepository;
    private final TicketIssuanceService ticketIssuanceService;
    private final PaymentSettingsService paymentSettingsService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    // Preserved 7-arg constructor for existing PaymentServiceTest.
    public PaymentService(BookingRepository bookingRepository,
                          EventRepository eventRepository,
                          UserRepository userRepository,
                          BookingAuditRepository bookingAuditRepository,
                          TicketCodeGenerator ticketCodeGenerator,
                          PaymentProperties paymentProperties,
                          Clock clock) {
        this(bookingRepository, eventRepository, userRepository, bookingAuditRepository,
                ticketCodeGenerator, paymentProperties, clock, null, null, null, new ObjectMapper());
    }

    @Autowired
    public PaymentService(BookingRepository bookingRepository,
                          EventRepository eventRepository,
                          UserRepository userRepository,
                          BookingAuditRepository bookingAuditRepository,
                          TicketCodeGenerator ticketCodeGenerator,
                          PaymentProperties paymentProperties,
                          Clock clock,
                          PaymentRepository paymentRepository,
                          TicketIssuanceService ticketIssuanceService,
                          PaymentSettingsService paymentSettingsService,
                          ObjectMapper objectMapper) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.userRepository = userRepository;
        this.bookingAuditRepository = bookingAuditRepository;
        this.ticketCodeGenerator = ticketCodeGenerator;
        this.paymentProperties = paymentProperties;
        this.clock = clock;
        this.paymentRepository = paymentRepository;
        this.ticketIssuanceService = ticketIssuanceService;
        this.paymentSettingsService = paymentSettingsService;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Transactional
    public BookingResponse submitUtr(String userEmail, Long bookingId, PaymentSubmitRequest request) {
        String utr = request.utr() == null ? "" : request.utr().trim();
        if (!UTR_PATTERN.matcher(utr).matches()) {
            throw new BadRequestException("UTR must be a 12-digit number");
        }

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenOperationException("You can only submit payment for your own bookings");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Payment cannot be submitted for a booking with status " + booking.getStatus());
        }
        if (booking.getPaymentMethod() != PaymentMethod.UPI) {
            throw new BadRequestException("UTR can only be submitted for UPI bookings");
        }
        if (paymentRepository != null && paymentRepository.existsByBookingIdAndStatus(bookingId, PaymentTransactionStatus.SUCCESS)) {
            throw new ConflictException("Payment has already succeeded for this booking");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(now)) {
            throw new ConflictException("This booking's reservation hold has expired");
        }

        if (bookingRepository.existsByUtr(utr) && !utr.equals(booking.getUtr())) {
            throw new ConflictException("This UTR is already used");
        }
        if (paymentRepository != null && paymentRepository.existsByUtrAndBookingIdNotAndStatusIn(
                utr, bookingId, List.of(PaymentTransactionStatus.PENDING_VERIFICATION, PaymentTransactionStatus.SUCCESS))) {
            throw new ConflictException("This UTR is already used");
        }

        LocalDateTime verifyDeadline = now.plusHours(paymentProperties.getVerifyHoldHours());
        LocalDateTime extendedHold = (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isAfter(verifyDeadline))
                ? booking.getHoldExpiresAt()
                : verifyDeadline;

        booking.submitUtr(utr, now, extendedHold);

        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            Payment target = payments.stream()
                    .filter(p -> p.getPaymentMethod() == PaymentMethod.UPI
                            && (p.getStatus() == PaymentTransactionStatus.PENDING
                            || p.getStatus() == PaymentTransactionStatus.PENDING_VERIFICATION))
                    .findFirst()
                    .orElseGet(() -> paymentRepository.save(new Payment(
                            newPaymentReference(), booking, booking.getTotalAmount(),
                            PaymentMethod.UPI, "MANUAL_UPI", PaymentTransactionStatus.PENDING, now)));
            target.markPendingVerification(utr, now);
        }

        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_SUBMITTED,
                user.getEmail(), "Submitted UPI UTR " + utr + " (pending manual verification)", now));

        return BookingResponse.from(booking);
    }

    /**
     * Switches or retries a payment method while a booking is still PENDING and within its hold window.
     */
    @Transactional
    public BookingResponse switchOrRetryPayment(String userEmail, Long bookingId, PaymentMethod newMethod) {
        if (newMethod != PaymentMethod.UPI && newMethod != PaymentMethod.CASH && newMethod != PaymentMethod.RAZORPAY) {
            throw new BadRequestException("Payment method must be UPI, CASH, or RAZORPAY");
        }
        if (newMethod == PaymentMethod.UPI && paymentSettingsService != null && !paymentSettingsService.isUpiConfigured()) {
            throw new BadRequestException("UPI payments are currently unavailable.");
        }
        if (newMethod == PaymentMethod.CASH && paymentSettingsService != null && !paymentSettingsService.isCashEnabled()) {
            throw new BadRequestException("Cash on Booking is currently disabled.");
        }
        if (newMethod == PaymentMethod.RAZORPAY && !paymentProperties.isRazorpayConfigured()) {
            throw new BadRequestException("Online payment gateway is not configured.");
        }

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenOperationException("You can only manage your own bookings");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Only pending bookings can retry or switch payment method");
        }
        if (booking.getPaymentStatus() == PaymentStatus.SUBMITTED) {
            throw new ConflictException("Payment is already submitted and awaiting verification");
        }
        if (paymentRepository != null && paymentRepository.existsByBookingIdAndStatus(bookingId, PaymentTransactionStatus.SUCCESS)) {
            throw new ConflictException("Payment has already succeeded for this booking");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(now)) {
            throw new ConflictException("This booking's reservation hold has expired");
        }

        LocalDateTime eventStart = booking.getEvent().getStartTime();
        LocalDateTime newHold = newMethod == PaymentMethod.CASH
                ? now.plusHours(paymentProperties.getCashHoldHours())
                : now.plusMinutes(paymentProperties.getUpiHoldMinutes());
        if (newHold.isAfter(eventStart)) {
            newHold = eventStart;
        }

        booking.switchPaymentMethod(newMethod, newHold);

        if (paymentRepository != null) {
            List<Payment> existing = paymentRepository.findByBookingIdForUpdate(bookingId);
            for (Payment p : existing) {
                if (p.getStatus() == PaymentTransactionStatus.PENDING) {
                    p.markFailed("Replaced by new payment attempt (" + newMethod + ")", userEmail, now);
                }
            }
            String provider = switch (newMethod) {
                case UPI -> "MANUAL_UPI";
                case CASH -> "CASH_DESK";
                case RAZORPAY -> "RAZORPAY";
                default -> newMethod.name();
            };
            paymentRepository.save(new Payment(newPaymentReference(), booking, booking.getTotalAmount(),
                    newMethod, provider, PaymentTransactionStatus.PENDING, now));
        }

        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_RETRY,
                user.getEmail(), "Initiated payment retry via " + newMethod, now));

        return BookingResponse.from(booking);
    }

    /**
     * Creates a Razorpay order on the server using the booking's server-computed amount.
     */
    @Transactional
    public GatewayOrderResponse createGatewayOrder(String userEmail, Long bookingId) {
        if (!paymentProperties.isRazorpayConfigured()) {
            throw new BadRequestException("Online payment gateway credentials are not configured on the server");
        }
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenOperationException("You can only pay for your own bookings");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Booking is no longer pending");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (booking.getHoldExpiresAt() != null && booking.getHoldExpiresAt().isBefore(now)) {
            throw new ConflictException("This booking's reservation hold has expired");
        }
        if (paymentRepository != null && paymentRepository.existsByBookingIdAndStatus(bookingId, PaymentTransactionStatus.SUCCESS)) {
            throw new ConflictException("Payment has already succeeded for this booking");
        }

        long amountPaise = booking.getTotalAmount().multiply(BigDecimal.valueOf(100)).longValueExact();
        if (amountPaise <= 0) {
            throw new BadRequestException("Free bookings do not require gateway payment");
        }

        String orderId = callRazorpayCreateOrder(amountPaise, booking.getBookingReference());
        String paymentRef = newPaymentReference();

        if (paymentRepository != null) {
            List<Payment> existing = paymentRepository.findByBookingIdForUpdate(bookingId);
            for (Payment p : existing) {
                if (p.getStatus() == PaymentTransactionStatus.PENDING) {
                    p.markFailed("Superseded by Razorpay order " + orderId, userEmail, now);
                }
            }
            Payment payment = new Payment(paymentRef, booking, booking.getTotalAmount(),
                    PaymentMethod.RAZORPAY, "RAZORPAY", PaymentTransactionStatus.PENDING, now);
            payment.attachGatewayOrder(orderId, now);
            paymentRepository.save(payment);
        }

        return new GatewayOrderResponse(
                paymentRef,
                orderId,
                paymentProperties.getRazorpayKeyId(),
                booking.getTotalAmount(),
                amountPaise,
                "INR",
                booking.getBookingReference(),
                booking.getEvent().getTitle(),
                user.getName(),
                user.getEmail()
        );
    }

    /**
     * Verifies a Razorpay callback signature using HMAC-SHA256 and confirms the booking atomically.
     */
    @Transactional
    public BookingResponse verifyGatewayPayment(String userEmail, Long bookingId, GatewayVerifyRequest request) {
        if (!paymentProperties.isRazorpayConfigured()) {
            throw new BadRequestException("Online payment gateway credentials are not configured");
        }
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));

        if (!booking.getUser().getId().equals(user.getId())) {
            throw new ForbiddenOperationException("You can only verify payments for your own bookings");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String payload = request.razorpayOrderId().trim() + "|" + request.razorpayPaymentId().trim();
        boolean validSignature = verifyHmacSha256(payload, request.razorpaySignature().trim(),
                paymentProperties.getRazorpayKeySecret());

        if (!validSignature) {
            if (paymentRepository != null) {
                paymentRepository.findByGatewayOrderIdForUpdate(request.razorpayOrderId().trim())
                        .ifPresent(p -> p.markFailed("Invalid gateway signature", userEmail, now));
            }
            bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_FAILED,
                    userEmail, "Gateway signature verification failed for order " + request.razorpayOrderId(), now));
            throw new BadRequestException("Payment signature verification failed");
        }

        return confirmGatewayOrderInternal(
                request.razorpayOrderId().trim(),
                request.razorpayPaymentId().trim(),
                request.razorpaySignature().trim(),
                "gateway:" + userEmail,
                now);
    }

    /**
     * Handles verified Razorpay server-to-server webhooks.
     */
    @Transactional
    public void handleRazorpayWebhook(String rawBody, String signatureHeader) {
        String webhookSecret = paymentProperties.getRazorpayWebhookSecret();
        if (webhookSecret == null || webhookSecret.isBlank()) {
            throw new BadRequestException("Webhook secret is not configured");
        }
        if (signatureHeader == null || !verifyHmacSha256(rawBody, signatureHeader.trim(), webhookSecret)) {
            throw new ForbiddenOperationException("Invalid webhook signature");
        }
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String eventType = root.path("event").asText("");
            JsonNode paymentEntity = root.path("payload").path("payment").path("entity");
            String orderId = paymentEntity.path("order_id").asText("");
            String paymentId = paymentEntity.path("id").asText("");
            if (orderId.isBlank()) {
                return;
            }
            LocalDateTime now = LocalDateTime.now(clock);
            if ("payment.captured".equals(eventType) || "order.paid".equals(eventType)) {
                confirmGatewayOrderInternal(orderId, paymentId, signatureHeader, "razorpay-webhook", now);
            } else if ("payment.failed".equals(eventType) && paymentRepository != null) {
                paymentRepository.findByGatewayOrderIdForUpdate(orderId).ifPresent(p -> {
                    if (p.getStatus() == PaymentTransactionStatus.PENDING) {
                        String reason = paymentEntity.path("error_description").asText("Payment failed at gateway");
                        p.markFailed(reason, "razorpay-webhook", now);
                        bookingAuditRepository.save(new BookingAudit(
                                p.getBooking(), AuditAction.PAYMENT_FAILED, "razorpay-webhook", reason, now));
                    }
                });
            }
        } catch (ForbiddenOperationException | BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to process Razorpay webhook", ex);
            throw new BadRequestException("Malformed webhook payload");
        }
    }

    private BookingResponse confirmGatewayOrderInternal(String orderId, String paymentId,
                                                        String signature, String actor, LocalDateTime now) {
        if (paymentRepository == null) {
            throw new IllegalStateException("Payment repository unavailable");
        }
        Payment payment = paymentRepository.findByGatewayOrderIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment order not found"));

        Booking booking = bookingRepository.findByIdForUpdate(payment.getBooking().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (payment.getStatus() == PaymentTransactionStatus.SUCCESS && booking.getStatus() == BookingStatus.CONFIRMED) {
            return BookingResponse.from(booking);
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Booking is no longer pending (status: " + booking.getStatus() + ")");
        }

        eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        payment.markGatewaySuccess(paymentId, signature, actor, now);
        String ticketCode = generateAndAssignTickets(booking);
        booking.approvePayment(actor, now, ticketCode);
        if (ticketIssuanceService != null) {
            List<Ticket> tickets = ticketIssuanceService.ensureTicketsForBooking(booking);
            if (!tickets.isEmpty()) {
                booking.assignTicketCodeIfMissing(tickets.get(0).getTicketCode());
            }
        }
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_APPROVED,
                actor, "Verified online gateway payment (" + paymentId + ")", now));

        return BookingResponse.from(booking);
    }

    @Transactional
    public AdminBookingResponse approvePayment(String adminEmail, Long bookingId) {
        // Lock booking first, then event (matches cancelBooking lock order).
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Booking is no longer pending (current status: " + booking.getStatus() + ")");
        }
        if (booking.getPaymentMethod() != PaymentMethod.UPI) {
            throw new BadRequestException("Only UPI bookings can be approved here");
        }
        if (booking.getPaymentStatus() != PaymentStatus.SUBMITTED) {
            throw new ConflictException("Cannot approve UPI payment before UTR is submitted");
        }

        eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found for this booking"));

        LocalDateTime now = LocalDateTime.now(clock);
        String ticketCode = generateAndAssignTickets(booking);
        booking.approvePayment(adminEmail, now, ticketCode);
        if (ticketIssuanceService != null) {
            ticketIssuanceService.ensureTicketsForBooking(booking);
        }

        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            Payment target = payments.stream()
                    .filter(p -> p.getStatus() == PaymentTransactionStatus.PENDING_VERIFICATION
                            || p.getStatus() == PaymentTransactionStatus.PENDING)
                    .findFirst()
                    .orElseGet(() -> paymentRepository.save(new Payment(
                            newPaymentReference(), booking, booking.getTotalAmount(),
                            PaymentMethod.UPI, "MANUAL_UPI", PaymentTransactionStatus.PENDING_VERIFICATION, now)));
            target.markSuccess(adminEmail, now);
        }

        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_APPROVED,
                adminEmail, "Approved UPI payment (UTR " + booking.getUtr() + ")", now));

        return AdminBookingResponse.from(booking);
    }

    @Transactional
    public AdminBookingResponse markCashReceived(String adminEmail, Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Booking is no longer pending (current status: " + booking.getStatus() + ")");
        }
        if (booking.getPaymentMethod() != PaymentMethod.CASH) {
            throw new BadRequestException("Only cash bookings can be marked as cash received");
        }

        eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found for this booking"));

        LocalDateTime now = LocalDateTime.now(clock);
        String ticketCode = generateAndAssignTickets(booking);
        booking.markCashReceived(adminEmail, now, ticketCode);
        if (ticketIssuanceService != null) {
            ticketIssuanceService.ensureTicketsForBooking(booking);
        }

        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            Payment target = payments.stream()
                    .filter(p -> p.getStatus() == PaymentTransactionStatus.PENDING)
                    .findFirst()
                    .orElseGet(() -> paymentRepository.save(new Payment(
                            newPaymentReference(), booking, booking.getTotalAmount(),
                            PaymentMethod.CASH, "CASH_DESK", PaymentTransactionStatus.PENDING, now)));
            target.markSuccess(adminEmail, now);
        }

        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.CASH_RECEIVED,
                adminEmail, "Marked cash payment received", now));

        return AdminBookingResponse.from(booking);
    }

    @Transactional
    public AdminBookingResponse rejectPayment(String adminEmail, Long bookingId, PaymentRejectRequest request) {
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isBlank()) {
            throw new BadRequestException("Rejection reason is required");
        }
        if (reason.length() > 255) {
            reason = reason.substring(0, 255);
        }

        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));

        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ConflictException("Booking is no longer pending (current status: " + booking.getStatus() + ")");
        }

        Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found for this booking"));

        LocalDateTime now = LocalDateTime.now(clock);
        booking.rejectPayment(adminEmail, now, reason);
        event.releaseSeats(booking.getQuantity());

        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatus.PENDING
                        || p.getStatus() == PaymentTransactionStatus.PENDING_VERIFICATION) {
                    p.markFailed(reason, adminEmail, now);
                }
            }
        }

        String details = "Payment rejected (" + reason + "); " + booking.getQuantity() + " seat(s) returned";
        if (details.length() > 255) {
            details = details.substring(0, 255);
        }
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.PAYMENT_REJECTED,
                adminEmail, details, now));

        return AdminBookingResponse.from(booking);
    }

    @Transactional
    public AdminBookingResponse markRefunded(String adminEmail, Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));

        if (booking.getStatus() != BookingStatus.CANCELLED || booking.getPaymentStatus() != PaymentStatus.REFUND_DUE) {
            throw new ConflictException("Booking is not awaiting a manual refund");
        }

        LocalDateTime now = LocalDateTime.now(clock);
        booking.markRefunded();

        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatus.SUCCESS) {
                    p.markRefunded(adminEmail, now);
                }
            }
        }

        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.REFUNDED,
                adminEmail, "Manual refund marked as completed", now));

        return AdminBookingResponse.from(booking);
    }

    @Transactional(readOnly = true)
    public List<PaymentRecordResponse> getMyPayments(String userEmail) {
        if (paymentRepository == null) {
            return List.of();
        }
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
        return paymentRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream().map(PaymentRecordResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentRecordResponse> getBookingPayments(String userEmail, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id " + bookingId));
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User account not found"));
        if (!booking.getUser().getId().equals(user.getId()) && user.getRole() != com.incubyte.ticketbooking.entity.Role.ADMIN) {
            throw new ForbiddenOperationException("You can only view your own payment history");
        }
        if (paymentRepository == null) {
            return List.of();
        }
        return paymentRepository.findByBookingIdOrderByCreatedAtDesc(bookingId)
                .stream().map(PaymentRecordResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentRecordResponse> listAdminPayments(PaymentTransactionStatus status,
                                                               PaymentMethod method,
                                                               int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Page must be 0 or more and size must be at least 1");
        }
        if (paymentRepository == null) {
            return new PageResponse<>(List.of(), 0, size, 0, 0);
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE));
        Page<Payment> result = paymentRepository.findAdminPayments(status, method, pageable);
        List<PaymentRecordResponse> content = result.getContent().stream().map(PaymentRecordResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminBookingResponse> listAdminBookings(BookingStatus status, PaymentMethod paymentMethod,
                                                                String search, int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Page must be 0 or more and size must be at least 1");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
        String likeSearch = (search == null || search.isBlank()) ? null : "%" + search.trim().toLowerCase() + "%";
        Page<Booking> result = bookingRepository.findAdminBookings(status, paymentMethod, likeSearch, pageable);
        List<AdminBookingResponse> content = result.getContent().stream().map(AdminBookingResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PendingCountResponse getPendingCounts() {
        long pendingCount = bookingRepository.countByStatus(BookingStatus.PENDING);
        long needsActionCount = bookingRepository.countNeedsAction(
                BookingStatus.PENDING, PaymentMethod.CASH, PaymentStatus.SUBMITTED);
        return new PendingCountResponse(pendingCount, needsActionCount);
    }

    private String generateAndAssignTickets(Booking booking) {
        String primaryCode = booking.getTicketCode() != null ? booking.getTicketCode() : newUniqueTicketCode();
        booking.assignTicketCodeIfMissing(primaryCode);
        return primaryCode;
    }

    private String newUniqueTicketCode() {
        if (ticketIssuanceService != null) {
            return ticketIssuanceService.newUniqueTicketCode();
        }
        for (int attempt = 0; attempt < MAX_TICKET_CODE_ATTEMPTS; attempt++) {
            String code = ticketCodeGenerator.generate();
            if (!bookingRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique ticket code");
    }

    private String newPaymentReference() {
        if (paymentRepository == null) {
            return "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        }
        for (int attempt = 0; attempt < MAX_TICKET_CODE_ATTEMPTS; attempt++) {
            String ref = "PAY-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
            if (!paymentRepository.existsByPaymentReference(ref)) {
                return ref;
            }
        }
        throw new IllegalStateException("Could not generate a unique payment reference");
    }

    private String callRazorpayCreateOrder(long amountPaise, String receipt) {
        try {
            String auth = Base64.getEncoder().encodeToString(
                    (paymentProperties.getRazorpayKeyId() + ":" + paymentProperties.getRazorpayKeySecret())
                            .getBytes(StandardCharsets.UTF_8));
            String json = objectMapper.writeValueAsString(Map.of(
                    "amount", amountPaise,
                    "currency", "INR",
                    "receipt", receipt
            ));
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.razorpay.com/v1/orders"))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(15))
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.error("Razorpay create order failed: status={} body={}", response.statusCode(), response.body());
                throw new BadRequestException("Payment gateway could not create order. Please try again or use another method.");
            }
            JsonNode node = objectMapper.readTree(response.body());
            return node.get("id").asText();
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Error calling Razorpay API", ex);
            throw new BadRequestException("Payment gateway is temporarily unreachable.");
        }
    }

    private boolean verifyHmacSha256(String payload, String providedHexSignature, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expectedHex = HexFormat.of().formatHex(digest);
            return MessageDigest.isEqual(
                    expectedHex.getBytes(StandardCharsets.UTF_8),
                    providedHexSignature.toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return false;
        }
    }
}
