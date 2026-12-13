package com.incubyte.ticketbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(name = "tickets", uniqueConstraints = {
        @UniqueConstraint(name = "uk_ticket_code", columnNames = {"ticket_code"}),
        @UniqueConstraint(name = "uk_ticket_booking_number", columnNames = {"booking_id", "ticket_number"})
}, indexes = {
        @Index(name = "idx_tickets_event_status", columnList = "event_id, status"),
        @Index(name = "idx_tickets_booking", columnList = "booking_id")
})
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ticket_code", nullable = false, length = 40)
    private String ticketCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "ticket_number", nullable = false)
    private int ticketNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    @Column(name = "checked_in_by", length = 150)
    private String checkedInBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Ticket() {
    }

    public Ticket(String ticketCode, Booking booking, int ticketNumber, LocalDateTime createdAt) {
        this.ticketCode = ticketCode;
        this.booking = booking;
        this.event = booking.getEvent();
        this.user = booking.getUser();
        this.ticketNumber = ticketNumber;
        this.status = TicketStatus.ACTIVE;
        this.createdAt = createdAt;
    }

    public void checkIn(String staffEmail, LocalDateTime now) {
        this.status = TicketStatus.USED;
        this.checkedInAt = now;
        this.checkedInBy = staffEmail;
    }

    public void cancel() {
        if (this.status == TicketStatus.ACTIVE) {
            this.status = TicketStatus.CANCELLED;
        }
    }

    public Long getId() {
        return id;
    }

    public String getTicketCode() {
        return ticketCode;
    }

    public Booking getBooking() {
        return booking;
    }

    public Event getEvent() {
        return event;
    }

    public User getUser() {
        return user;
    }

    public int getTicketNumber() {
        return ticketNumber;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public LocalDateTime getCheckedInAt() {
        return checkedInAt;
    }

    public String getCheckedInBy() {
        return checkedInBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
