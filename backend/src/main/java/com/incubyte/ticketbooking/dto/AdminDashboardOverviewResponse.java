package com.incubyte.ticketbooking.dto;

import java.math.BigDecimal;
import java.util.List;

public record AdminDashboardOverviewResponse(
        long totalUsers,
        long totalEvents,
        long totalBookings,
        long confirmedBookings,
        long pendingBookings,
        long cancelledBookings,
        long pendingPaymentsCount,
        long pendingVerificationCount,
        long successfulPaymentsCount,
        long failedPaymentsCount,
        long cashPendingCount,
        BigDecimal cashPendingAmount,
        BigDecimal totalVerifiedRevenue,
        long totalActiveTickets,
        long totalCheckedInTickets,
        List<EventStatsResponse> eventStats,
        List<PaymentRecordResponse> recentTransactions,
        List<AdminBookingResponse> recentBookings,
        List<TicketScanLogResponse> recentScans) {
}
