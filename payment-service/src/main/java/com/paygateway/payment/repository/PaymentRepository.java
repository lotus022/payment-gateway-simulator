package com.paygateway.payment.repository;

import com.paygateway.common.PaymentStatus;
import com.paygateway.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByPaymentId(String paymentId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    boolean existsByPaymentId(String paymentId);

    List<Payment> findByStatusIn(List<PaymentStatus> statuses);

    long countByStatus(PaymentStatus status);

    @Query("SELECT COUNT(p) FROM Payment p WHERE p.status IN ('INITIATED', 'AUTHORISED', 'CAPTURED', 'SETTLEMENT_PENDING', 'REFUND_REQUESTED', 'REFUND_PROCESSING')")
    long countActive();

    List<Payment> findByMerchantIdOrderByCreatedAtDesc(String merchantId);

    List<Payment> findByMerchantIdAndStatus(String merchantId, PaymentStatus status);

    @Query("SELECT SUM(p.amount) FROM Payment p WHERE p.merchantId = :merchantId AND p.status ='SETTLED'")
    BigDecimal sumSettledAmountByMerchant(@Param("merchantId") String merchantId);

    List<Payment> findByCreatedAtBetween(Instant from, Instant to);

    @Query("SELECT p FROM Payment p WHERE p.status = 'INITIATED' AND p.createdAt < :cutoff")
    List<Payment> findExpiredInitiatedPayments(@Param("cutoff") Instant cutoff);

    @Modifying
    @Query("UPDATE Payment p SET p.status= :newStatus, p.updatedAt= :now WHERE p.status= :currentStatus")
    int bulkUpdateStatus(@Param("currentStatus") PaymentStatus currentStatus,
                         @Param("newStatus") PaymentStatus newStatus,
                         @Param("now") Instant now);
}
