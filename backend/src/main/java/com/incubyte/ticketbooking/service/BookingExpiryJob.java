package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.config.PaymentProperties;
import com.incubyte.ticketbooking.entity.AuditAction;
import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingAudit;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.repository.BookingAuditRepository;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

// Periodically releases seats for PENDING bookings whose payment hold has timed out.
@Component
public class BookingExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryJob.class);
    private static final int BATCH_SIZE = 50;

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final BookingAuditRepository bookingAuditRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentProperties paymentProperties;
    private final Clock clock;
    private final TransactionTemplate transactionTemplate;

    public BookingExpiryJob(BookingRepository bookingRepository,
                            EventRepository eventRepository,
                            BookingAuditRepository bookingAuditRepository,
                            PaymentProperties paymentProperties,
                            Clock clock,
                            PlatformTransactionManager transactionManager) {
        this(bookingRepository, eventRepository, bookingAuditRepository, null,
                paymentProperties, clock, transactionManager);
    }

    @Autowired
    public BookingExpiryJob(BookingRepository bookingRepository,
                            EventRepository eventRepository,
                            BookingAuditRepository bookingAuditRepository,
                            PaymentRepository paymentRepository,
                            PaymentProperties paymentProperties,
                            Clock clock,
                            PlatformTransactionManager transactionManager) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.bookingAuditRepository = bookingAuditRepository;
        this.paymentRepository = paymentRepository;
        this.paymentProperties = paymentProperties;
        this.clock = clock;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Scheduled(fixedDelay = 60000)
    public void scheduledExpire() {
        if (!paymentProperties.isExpiryJobEnabled() || !paymentProperties.isEnabled()) {
            return;
        }
        expireExpiredBookings();
    }

    // Callable directly in tests. Processes each booking in its own transaction so one failure never stops others.
    public int expireExpiredBookings() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Long> candidateIds = bookingRepository.findExpiredPendingBookingIds(
                BookingStatus.PENDING, now, PageRequest.of(0, BATCH_SIZE));

        int expiredCount = 0;
        for (Long bookingId : candidateIds) {
            try {
                boolean expired = Boolean.TRUE.equals(
                        transactionTemplate.execute(status -> expireSingleBooking(bookingId, now)));
                if (expired) {
                    expiredCount++;
                }
            } catch (Exception ex) {
                log.error("Failed to expire booking id {}", bookingId, ex);
            }
        }
        return expiredCount;
    }

    private boolean expireSingleBooking(Long bookingId, LocalDateTime now) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId).orElse(null);
        if (booking == null || booking.getStatus() != BookingStatus.PENDING) {
            return false;
        }
        if (booking.getHoldExpiresAt() == null || !booking.getHoldExpiresAt().isBefore(now)) {
            return false;
        }

        Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new IllegalStateException("Event not found for booking " + bookingId));

        booking.expire(now);
        event.releaseSeats(booking.getQuantity());
        if (paymentRepository != null) {
            List<Payment> payments = paymentRepository.findByBookingIdForUpdate(bookingId);
            for (Payment p : payments) {
                if (p.getStatus() == PaymentTransactionStatus.PENDING
                        || p.getStatus() == PaymentTransactionStatus.PENDING_VERIFICATION) {
                    p.markFailed("Reservation hold expired", "system", now);
                }
            }
        }
        bookingAuditRepository.save(new BookingAudit(booking, AuditAction.EXPIRED, "system",
                "Reservation hold expired; " + booking.getQuantity() + " seat(s) returned", now));
        return true;
    }
}
