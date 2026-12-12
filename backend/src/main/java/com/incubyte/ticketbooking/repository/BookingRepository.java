package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    List<Booking> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByEventId(Long eventId);

    boolean existsByBookingReference(String bookingReference);

    // Locks the booking row so two cancel requests for the same booking run one after another.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(b.quantity), 0) from Booking b where b.event.id = :eventId and b.status = :status")
    long sumQuantityByEventAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);

    @Query("select coalesce(sum(b.totalAmount), 0) from Booking b where b.event.id = :eventId and b.status = :status")
    BigDecimal sumTotalAmountByEventAndStatus(@Param("eventId") Long eventId, @Param("status") BookingStatus status);

    long countByEventIdAndStatus(Long eventId, BookingStatus status);
}
