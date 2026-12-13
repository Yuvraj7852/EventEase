package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.AdminBookingResponse;
import com.incubyte.ticketbooking.dto.AdminDashboardOverviewResponse;
import com.incubyte.ticketbooking.dto.AdminUserResponse;
import com.incubyte.ticketbooking.dto.EventResponse;
import com.incubyte.ticketbooking.dto.EventStatsResponse;
import com.incubyte.ticketbooking.dto.PageResponse;
import com.incubyte.ticketbooking.dto.PaymentRecordResponse;
import com.incubyte.ticketbooking.dto.TicketScanLogResponse;
import com.incubyte.ticketbooking.entity.BookingStatus;
import com.incubyte.ticketbooking.entity.Event;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentStatus;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.TicketStatus;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.BadRequestException;
import com.incubyte.ticketbooking.exception.ResourceNotFoundException;
import com.incubyte.ticketbooking.repository.BookingRepository;
import com.incubyte.ticketbooking.repository.EventRepository;
import com.incubyte.ticketbooking.repository.PaymentRepository;
import com.incubyte.ticketbooking.repository.TicketRepository;
import com.incubyte.ticketbooking.repository.TicketScanLogRepository;
import com.incubyte.ticketbooking.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class AdminDashboardService {

    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final TicketRepository ticketRepository;
    private final TicketScanLogRepository ticketScanLogRepository;
    private final EventService eventService;

    public AdminDashboardService(UserRepository userRepository,
                                 EventRepository eventRepository,
                                 BookingRepository bookingRepository,
                                 PaymentRepository paymentRepository,
                                 TicketRepository ticketRepository,
                                 TicketScanLogRepository ticketScanLogRepository,
                                 EventService eventService) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.ticketRepository = ticketRepository;
        this.ticketScanLogRepository = ticketScanLogRepository;
        this.eventService = eventService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardOverviewResponse getOverview() {
        long totalUsers = userRepository.count();
        long totalEvents = eventRepository.count();
        long totalBookings = bookingRepository.count();
        long confirmedBookings = bookingRepository.countByStatus(BookingStatus.CONFIRMED);
        long pendingBookings = bookingRepository.countByStatus(BookingStatus.PENDING);
        long cancelledBookings = bookingRepository.countByStatus(BookingStatus.CANCELLED);

        long pendingPaymentsCount = paymentRepository.countByStatus(PaymentTransactionStatus.PENDING);
        long pendingVerificationCount = paymentRepository.countByStatus(PaymentTransactionStatus.PENDING_VERIFICATION);
        long successfulPaymentsCount = paymentRepository.countByStatus(PaymentTransactionStatus.SUCCESS);
        long failedPaymentsCount = paymentRepository.countByStatus(PaymentTransactionStatus.FAILED);

        long cashPendingCount = paymentRepository.countByPaymentMethodAndStatus(
                PaymentMethod.CASH, PaymentTransactionStatus.PENDING);
        BigDecimal cashPendingAmount = paymentRepository.sumAmountByMethodAndStatus(
                PaymentMethod.CASH, PaymentTransactionStatus.PENDING);

        // Revenue strictly from verified successful payments (plus legacy confirmed bookings if any).
        BigDecimal verifiedPaymentSum = paymentRepository.sumAmountByStatus(PaymentTransactionStatus.SUCCESS);
        BigDecimal bookingPaidRevenue = bookingRepository.sumVerifiedRevenue(BookingStatus.CONFIRMED, PaymentStatus.PAID);
        BigDecimal totalVerifiedRevenue = verifiedPaymentSum.compareTo(bookingPaidRevenue) >= 0
                ? verifiedPaymentSum
                : bookingPaidRevenue;

        long totalActiveTickets = ticketRepository.countByStatus(TicketStatus.ACTIVE);
        long totalCheckedInTickets = ticketRepository.countByStatus(TicketStatus.USED);

        List<Event> allEvents = eventRepository.findAllByOrderByStartTimeDesc();
        List<EventStatsResponse> eventStats = allEvents.stream()
                .map(e -> eventService.getEventStats(e.getId()))
                .toList();

        List<PaymentRecordResponse> recentTransactions = paymentRepository.findTop10ByOrderByCreatedAtDesc()
                .stream().map(PaymentRecordResponse::from).toList();
        List<AdminBookingResponse> recentBookings = bookingRepository.findTop10ByOrderByCreatedAtDesc()
                .stream().map(AdminBookingResponse::from).toList();
        List<TicketScanLogResponse> recentScans = ticketScanLogRepository.findTop20ByOrderByScannedAtDesc()
                .stream().map(TicketScanLogResponse::from).toList();

        return new AdminDashboardOverviewResponse(
                totalUsers,
                totalEvents,
                totalBookings,
                confirmedBookings,
                pendingBookings,
                cancelledBookings,
                pendingPaymentsCount,
                pendingVerificationCount,
                successfulPaymentsCount,
                failedPaymentsCount,
                cashPendingCount,
                cashPendingAmount,
                totalVerifiedRevenue,
                totalActiveTickets,
                totalCheckedInTickets,
                eventStats,
                recentTransactions,
                recentBookings,
                recentScans
        );
    }

    @Transactional(readOnly = true)
    public List<EventResponse> listAllEventsForAdmin() {
        return eventRepository.findAllByOrderByStartTimeDesc()
                .stream().map(EventResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> listUsers(int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Invalid page or size");
        }
        Page<User> result = userRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(page, Math.min(size, 50)));
        List<AdminUserResponse> content = result.getContent().stream().map(AdminUserResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public AdminUserResponse updateUserRole(String actingAdminEmail, Long userId, Role newRole) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id " + userId));
        if (target.getEmail().equalsIgnoreCase(actingAdminEmail) && newRole != Role.ADMIN) {
            throw new BadRequestException("You cannot remove your own ADMIN role");
        }
        target.setRole(newRole);
        return AdminUserResponse.from(target);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketScanLogResponse> listScanLogs(int page, int size) {
        if (page < 0 || size < 1) {
            throw new BadRequestException("Invalid page or size");
        }
        var result = ticketScanLogRepository.findAllByOrderByScannedAtDesc(PageRequest.of(page, Math.min(size, 50)));
        List<TicketScanLogResponse> content = result.getContent().stream().map(TicketScanLogResponse::from).toList();
        return new PageResponse<>(content, result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }
}
