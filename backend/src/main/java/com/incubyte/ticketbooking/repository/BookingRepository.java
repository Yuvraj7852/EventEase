package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    @EntityGraph(attributePaths = {"event"})
    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByEventId(Long eventId);

    boolean existsByBookingReference(String bookingReference);

    boolean existsByTicketCode(String ticketCode);

    boolean existsByUtr(String utr);

    @EntityGraph(attributePaths = {"user", "event"})
    Optional<Booking> findByTicketCode(String ticketCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.ticketCode = :ticketCode")
    Optional<Booking> findByTicketCodeForUpdate(@Param("ticketCode") String ticketCode);

    // Locks the booking row so two cancel or payment requests for the same booking run one after another.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(b.quantity), 0) from Booking b where b.event.id = :eventId and b.status = :status")
    long sumQuantityByEventAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);

    @Query("select coalesce(sum(b.totalAmount), 0) from Booking b where b.event.id = :eventId and b.status = :status")
    BigDecimal sumTotalAmountByEventAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);

    long countByEventIdAndStatus(Long eventId, BookingStatus status);

    long countByStatus(BookingStatus status);

    @Query("select count(b) from Booking b where b.status = :status and (b.paymentMethod = :cashMethod or b.paymentStatus = :submittedStatus)")
    long countNeedsAction(@Param("status") BookingStatus status,
                          @Param("cashMethod") PaymentMethod cashMethod,
                          @Param("submittedStatus") PaymentStatus submittedStatus);

    @EntityGraph(attributePaths = {"user", "event"})
    @Query("""
            select b from Booking b
            where (:status is null or b.status = :status)
              and (:paymentMethod is null or b.paymentMethod = :paymentMethod)
              and (:search is null
                   or lower(b.bookingReference) like :search
                   or lower(b.user.email) like :search
                   or lower(b.user.name) like :search
                   or lower(b.event.title) like :search
                   or lower(coalesce(b.utr, '')) like :search)
            """)
    Page<Booking> findAdminBookings(@Param("status") BookingStatus status,
                                    @Param("paymentMethod") PaymentMethod paymentMethod,
                                    @Param("search") String search,
                                    Pageable pageable);

    @EntityGraph(attributePaths = {"user", "event"})
    List<Booking> findTop10ByOrderByCreatedAtDesc();

    @Query("select coalesce(sum(b.totalAmount), 0) from Booking b where b.status = :status and b.paymentStatus = :paidStatus")
    BigDecimal sumVerifiedRevenue(@Param("status") BookingStatus status, @Param("paidStatus") PaymentStatus paidStatus);

    @Query("select coalesce(sum(b.totalAmount), 0) from Booking b where b.event.id = :eventId and b.status = :status and b.paymentStatus = :paidStatus")
    BigDecimal sumVerifiedRevenueByEvent(@Param("eventId") Long eventId,
                                         @Param("status") BookingStatus status,
                                         @Param("paidStatus") PaymentStatus paidStatus);

    @Query("select b.id from Booking b where b.status = :status and b.holdExpiresAt is not null and b.holdExpiresAt < :now")
    List<Long> findExpiredPendingBookingIds(@Param("status") BookingStatus status,
                                            @Param("now") LocalDateTime now,
                                            Pageable pageable);
}
