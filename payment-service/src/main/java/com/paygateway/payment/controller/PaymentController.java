package com.paygateway.payment.controller;

import com.paygateway.common.dto.PaymentRequest;
import com.paygateway.common.dto.PaymentResponse;
import com.paygateway.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("api/v1/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {
    private final PaymentService paymentService;

    public ResponseEntity<PaymentResponse> initiatePayment(@RequestHeader("X-idempotency-key") String idempotencyKey, @Valid @RequestBody PaymentRequest paymentRequest) {
        log.info("POST /payments: merchantId={},idempotencyKey={}", paymentRequest.merchantId(), idempotencyKey);
        PaymentResponse paymentResponse = paymentService.initiatePayment(idempotencyKey, paymentRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentResponse);
    }
}
