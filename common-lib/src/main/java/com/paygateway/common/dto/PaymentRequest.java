package com.paygateway.common.dto;

import java.math.BigDecimal;

public record PaymentRequest(
        String merchantId,
        BigDecimal amount,
        String currency,
        String bankCode,
        String cardLastFour,
        String description
) {
}
