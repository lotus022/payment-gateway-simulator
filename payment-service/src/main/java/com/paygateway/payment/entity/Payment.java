package com.paygateway.payment.entity;

import com.paygateway.common.PaymentStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

import static com.paygateway.common.PaymentStatus.SETTLED;

@Entity
@Table(
        name = "payments",
        indexes = {
                @Index(name = "idx_payment_idempotency_key",
                        columnList = "idempotency_key",
                        unique = true),
                @Index(name = "idx_payment_status",
                        columnList = "status"),
                @Index(name = "idx_payment_merchant_id",
                        columnList = "merchant_id"),
                @Index(name = "idx_payments_payment_id",
                        columnList = "payment_id",
                        unique = true)
        }
)
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "payment_id", nullable = false, unique = true, length = 36)
    private String paymentId;
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 128)
    private String idempotencyKey;
    @Column(name = "amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;
    @Column(name = "currency", nullable = false, length = 3)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status;
    @Column(name = "merchant_id", nullable = false, length = 64)
    private String merchantId;
    @Column(name = "bank_code", nullable = false, length = 20)
    private String bankCode;
    @Column(name = "card_last_four", length = 4)
    private String cardLastFour;
    @Column(name = "discription", length = 500)
    private String description;
    @Column(name = "failure_reason", length = 500)
    private String FailureReason;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Column(name = "retry_count", nullable = false)
    @Builder.Default
    private int retryCount = 0;


    public boolean isTerminal() {
        return switch (status) {
            case EXPIRED, SETTLED, REFUNDED, AUTHORISATION_FAILED, CAPTURE_FAILED -> true;
            default -> false;
        };
    }

    public boolean isRefundable() {
        return status==SETTLED;
    }

    public void incrementRetryCount() {
        this.retryCount++;
    }

}
