package com.paygateway.common.dto;

import com.paygateway.common.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PayementRespone(
        String paymentId,
        PaymentStatus paymentStatus,
        BigDecimal amount,
        String currency,
        Instant createdAt,
        String message
) {
}
