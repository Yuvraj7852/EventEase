package com.incubyte.ticketbooking.repository;

import com.incubyte.ticketbooking.entity.Payment;
import com.incubyte.ticketbooking.entity.PaymentMethod;
import com.incubyte.ticketbooking.entity.PaymentTransactionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    boolean existsByPaymentReference(String paymentReference);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    List<Payment> findByUserIdOrderByCreatedAtDesc(Long userId);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    List<Payment> findByBookingIdOrderByCreatedAtDesc(Long bookingId);

    Optional<Payment> findFirstByBookingIdOrderByCreatedAtDesc(Long bookingId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.gatewayOrderId = :orderId")
    Optional<Payment> findByGatewayOrderIdForUpdate(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.booking.id = :bookingId order by p.createdAt desc")
    List<Payment> findByBookingIdForUpdate(@Param("bookingId") Long bookingId);

    boolean existsByUtrAndBookingIdNotAndStatusIn(String utr, Long bookingId, List<PaymentTransactionStatus> statuses);

    boolean existsByBookingIdAndStatus(Long bookingId, PaymentTransactionStatus status);

    long countByStatus(PaymentTransactionStatus status);

    long countByPaymentMethodAndStatus(PaymentMethod method, PaymentTransactionStatus status);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") PaymentTransactionStatus status);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.paymentMethod = :method and p.status = :status")
    BigDecimal sumAmountByMethodAndStatus(@Param("method") PaymentMethod method,
                                          @Param("status") PaymentTransactionStatus status);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    @Query("""
            select p from Payment p
            where (:status is null or p.status = :status)
              and (:method is null or p.paymentMethod = :method)
            order by p.createdAt desc, p.id desc
            """)
    Page<Payment> findAdminPayments(@Param("status") PaymentTransactionStatus status,
                                    @Param("method") PaymentMethod method,
                                    Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "event", "user"})
    List<Payment> findTop10ByOrderByCreatedAtDesc();
}
