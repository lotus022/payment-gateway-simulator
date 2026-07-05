package com.paygateway.common.event;

import com.paygateway.common.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentEvent(
        String paymentId,
        String idempotencyKey,
        String merchentId,
        BigDecimal amount,
        String currency,
        PaymentStatus paymentStatus,
        Instant occuredAt,
        String failureReason
) {
    public PaymentEvent{
        if(paymentId ==null || paymentId.isBlank()){
            throw new IllegalArgumentException( "paymentId cannot be null or blank" );
        }
        if(amount==null || amount.signum() <=0){
            throw new IllegalArgumentException( "amount must be positive" );
        }
        if(occuredAt==null ){
            occuredAt = Instant.now();
        }
    }
}
