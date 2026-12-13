package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.entity.Booking;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Ticket;
import com.incubyte.ticketbooking.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class TicketIssuanceService {

    private static final int MAX_TICKET_CODE_ATTEMPTS = 5;

    private final TicketRepository ticketRepository;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final Clock clock;

    public TicketIssuanceService(TicketRepository ticketRepository,
                                 TicketCodeGenerator ticketCodeGenerator,
                                 Clock clock) {
        this.ticketRepository = ticketRepository;
        this.ticketCodeGenerator = ticketCodeGenerator;
        this.clock = clock;
    }

    /**
     * Ensures that a confirmed booking has exactly {@code booking.getQuantity()} individual Ticket rows.
     * Idempotent: if tickets already exist, returns them without creating duplicates.
     */
    @Transactional
    public List<Ticket> ensureTicketsForBooking(Booking booking) {
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            return List.of();
        }
        List<Ticket> existing = ticketRepository.findByBookingIdForUpdate(booking.getId());
        if (existing.size() >= booking.getQuantity()) {
            if (booking.getTicketCode() == null && !existing.isEmpty()) {
                booking.assignTicketCodeIfMissing(existing.get(0).getTicketCode());
            }
            return existing;
        }

        LocalDateTime now = LocalDateTime.now(clock);
        List<Ticket> created = new ArrayList<>(existing);
        int startNumber = existing.size() + 1;

        for (int num = startNumber; num <= booking.getQuantity(); num++) {
            String code;
            if (num == 1 && booking.getTicketCode() != null && !ticketRepository.existsByTicketCode(booking.getTicketCode())) {
                code = booking.getTicketCode();
            } else {
                code = newUniqueTicketCode();
            }
            Ticket ticket = new Ticket(code, booking, num, now);
            // Preserve legacy single-booking check-in state if a legacy booking was already checked in before migration.
            if (booking.getCheckedInAt() != null) {
                ticket.checkIn(booking.getCheckedInBy() != null ? booking.getCheckedInBy() : "legacy", booking.getCheckedInAt());
            }
            created.add(ticketRepository.save(ticket));
        }

        if (booking.getTicketCode() == null && !created.isEmpty()) {
            booking.assignTicketCodeIfMissing(created.get(0).getTicketCode());
        }
        return created;
    }

    @Transactional
    public void cancelTicketsForBooking(Long bookingId) {
        List<Ticket> tickets = ticketRepository.findByBookingIdForUpdate(bookingId);
        for (Ticket ticket : tickets) {
            ticket.cancel();
        }
    }

    public String newUniqueTicketCode() {
        for (int attempt = 0; attempt < MAX_TICKET_CODE_ATTEMPTS; attempt++) {
            String code = ticketCodeGenerator.generate();
            if (!ticketRepository.existsByTicketCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Could not generate a unique ticket code");
    }
}
