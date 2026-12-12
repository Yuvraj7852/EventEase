package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.BookingAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingAuditRepository extends JpaRepository<BookingAudit, Long> {

    List<BookingAudit> findByBookingIdOrderByCreatedAtAscIdAsc(Long bookingId);
}
