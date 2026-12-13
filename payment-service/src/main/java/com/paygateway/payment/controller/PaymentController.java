package com.paygateway.payment.controller;

import com.paygateway.common.dto.PaymentRequest;
import com.paygateway.common.dto.PaymentResponse;
import com.paygateway.payment.service.IdempotencyService;
import com.paygateway.payment.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;


@RestController
@RequestMapping("api/v1/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {
    private final PaymentService paymentService;
    private final IdempotencyService idempotencyService;

    @PostMapping
    public ResponseEntity<PaymentResponse> initiatePayment(@RequestHeader("X-idempotency-key") String idempotencyKey, @Valid @RequestBody PaymentRequest paymentRequest) {
        log.info("POST /payments: merchantId={},idempotencyKey={}", paymentRequest.merchantId(), idempotencyKey);
        PaymentResponse paymentResponse = paymentService.initiatePayment(idempotencyKey, paymentRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(paymentResponse);
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> getPayment(@PathVariable String paymentId){
        return ResponseEntity.ok(paymentService.getPaymentById(paymentId));
    }

    @GetMapping
    public ResponseEntity<List<PaymentResponse>> getAllPayments(){
        return ResponseEntity.ok(paymentService.getAllPayment());
    }

    @GetMapping("/merchant/{merchantId}")
    public ResponseEntity<List<PaymentResponse>> getPayementsByMerchant(@PathVariable String merchantId){
        return ResponseEntity.ok(paymentService.getPaymentsByMerchant(merchantId));
    }

    @PostMapping("/{paymentId}/authorise")
    public ResponseEntity<PaymentResponse> authorisePayment(@PathVariable String paymentId){
        return ResponseEntity.ok(paymentService.authorisePayment(paymentId));
    }

    @PostMapping("{paymentId}/capture")
    public ResponseEntity<PaymentResponse> capturePayment(@PathVariable String paymentId){
        return ResponseEntity.ok(paymentService.capturePayment(paymentId));
    }

    @PostMapping("/{paymentId}/refund")
    public ResponseEntity<PaymentResponse> requestRefund(@PathVariable String paymentId){
        return ResponseEntity.ok(paymentService.requestRefund(paymentId));
    }

    @GetMapping("/idempotnecy/{key}/status")
    public ResponseEntity<Map<String,Object>> idemSatus(@PathVariable String idmepotentKey){
          return ResponseEntity.ok(Map.of("Exist",idempotencyService.exists(idmepotentKey), "ttlSecond",
                  idempotencyService.getRemainingTtlSeconds(idmepotentKey)));
    }

}
