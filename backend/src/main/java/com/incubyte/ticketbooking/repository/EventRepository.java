package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EventRepository extends JpaRepository<Event, Long> {

    // SELECT ... FOR UPDATE: only one transaction at a time can hold this event row.
    // Everyone else waits, so two users can never both take the last seat.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select e from Event e
            where e.startTime > :now
              and (lower(e.title) like :keyword or lower(coalesce(e.description, '')) like :keyword)
              and lower(e.venue) like :venue
              and (:category is null or upper(coalesce(e.category, 'GENERAL')) = upper(:category))
              and (:fromTime is null or e.startTime >= :fromTime)
              and (:toTime is null or e.startTime <= :toTime)
              and (:minPrice is null or e.price >= :minPrice)
              and (:maxPrice is null or e.price <= :maxPrice)
            """)
    Page<Event> searchUpcoming(@Param("now") LocalDateTime now,
                               @Param("keyword") String keyword,
                               @Param("venue") String venue,
                               @Param("category") String category,
                               @Param("fromTime") LocalDateTime fromTime,
                               @Param("toTime") LocalDateTime toTime,
                               @Param("minPrice") BigDecimal minPrice,
                               @Param("maxPrice") BigDecimal maxPrice,
                               Pageable pageable);

    List<Event> findAllByOrderByStartTimeDesc();
}
