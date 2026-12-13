package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.Ticket;
import com.incubyte.ticketbooking.entity.TicketStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    boolean existsByTicketCode(String ticketCode);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    List<Ticket> findByBookingIdOrderByTicketNumberAsc(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    Optional<Ticket> findByTicketCode(String ticketCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.ticketCode = :ticketCode")
    Optional<Ticket> findByTicketCodeForUpdate(@Param("ticketCode") String ticketCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Ticket t where t.booking.id = :bookingId order by t.ticketNumber asc")
    List<Ticket> findByBookingIdForUpdate(@Param("bookingId") Long bookingId);

    long countByEventIdAndStatus(Long eventId, TicketStatus status);

    long countByStatus(TicketStatus status);

    long countByBookingIdAndStatus(Long bookingId, TicketStatus status);
}
