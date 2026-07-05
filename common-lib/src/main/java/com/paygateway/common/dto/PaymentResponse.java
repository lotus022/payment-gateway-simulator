package com.paygateway.common.dto;

import com.paygateway.common.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(
        String paymentId,
        PaymentStatus paymentStatus,
        BigDecimal amount,
        String currency,
        String merchantId,
        Instant createdAt,
        String message
) {
}
