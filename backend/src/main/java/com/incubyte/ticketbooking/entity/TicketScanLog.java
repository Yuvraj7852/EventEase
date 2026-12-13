package com.incubyte.ticketbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "ticket_scans", indexes = {
        @Index(name = "idx_ticket_scans_scanned_at", columnList = "scanned_at"),
        @Index(name = "idx_ticket_scans_ticket", columnList = "ticket_id"),
        @Index(name = "idx_ticket_scans_actual_event", columnList = "actual_event_id")
})
public class TicketScanLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id")
    private Ticket ticket;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id")
    private Booking booking;

    @Column(name = "ticket_code", nullable = false, length = 80)
    private String ticketCode;

    @Column(name = "expected_event_id")
    private Long expectedEventId;

    @Column(name = "actual_event_id")
    private Long actualEventId;

    @Column(name = "scanned_by", nullable = false, length = 150)
    private String scannedBy;

    @Column(name = "result_state", nullable = false, length = 30)
    private String resultState;

    @Column(name = "action_type", nullable = false, length = 20)
    private String actionType;

    @Column(nullable = false, length = 255)
    private String details;

    @Column(name = "scanned_at", nullable = false)
    private LocalDateTime scannedAt;

    public TicketScanLog() {
    }

    public TicketScanLog(Ticket ticket, Booking booking, String ticketCode,
                         Long expectedEventId, Long actualEventId,
                         String scannedBy, String resultState, String actionType,
                         String details, LocalDateTime scannedAt) {
        this.ticket = ticket;
        this.booking = booking;
        this.ticketCode = ticketCode != null && ticketCode.length() > 80 ? ticketCode.substring(0, 80) : ticketCode;
        this.expectedEventId = expectedEventId;
        this.actualEventId = actualEventId;
        this.scannedBy = scannedBy;
        this.resultState = resultState;
        this.actionType = actionType;
        this.details = details != null && details.length() > 255 ? details.substring(0, 255) : details;
        this.scannedAt = scannedAt;
    }

    public Long getId() {
        return id;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public Booking getBooking() {
        return booking;
    }

    public String getTicketCode() {
        return ticketCode;
    }

    public Long getExpectedEventId() {
        return expectedEventId;
    }

    public Long getActualEventId() {
        return actualEventId;
    }

    public String getScannedBy() {
        return scannedBy;
    }

    public String getResultState() {
        return resultState;
    }

    public String getActionType() {
        return actionType;
    }

    public String getDetails() {
        return details;
    }

    public LocalDateTime getScannedAt() {
        return scannedAt;
    }
}
