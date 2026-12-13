package com.paygateway.payment.service;

import com.paygateway.common.PaymentStatus;
import com.paygateway.common.dto.PaymentRequest;
import com.paygateway.common.dto.PaymentResponse;
import com.paygateway.payment.entity.Payment;
import com.paygateway.payment.exception.InvalidStateTransitionException;
import com.paygateway.payment.exception.PaymentNotFoundException;
import com.paygateway.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Slf4j
@RequiredArgsConstructor
@Transactional
public class PaymentService {
    private final PaymentRepository paymentRepository;
    private final IdempotencyService idempotencyService;

    // ── VALID STATE TRANSITIONS ───────────────────────────────────────────
    // A payment can ONLY move in these directions.
    // Anything else throws InvalidStateTransitionException.
    //
    // Think of it as a graph:
    //   INITIATED        → AUTHORISED, AUTHORISATION_FAILED, EXPIRED
    //   AUTHORISED       → CAPTURED, CAPTURE_FAILED, EXPIRED
    //   CAPTURED         → SETTLEMENT_PENDING
    //   SETTLEMENT_PENDING → SETTLED, SETTLEMENT_FAILED
    //   SETTLED          → REFUND_REQUESTED
    //   REFUND_REQUESTED → REFUND_PROCESSING
    //   REFUND_PROCESSING → REFUNDED, REFUND_REQUESTED (retry)
    //
    // Everything else = INVALID

    private static final Map<PaymentStatus, Set<PaymentStatus>> VALID_TRANSITIONS = Map.of(
            PaymentStatus.INITIATED, Set.of(PaymentStatus.AUTHORISED, PaymentStatus.AUTHORISATION_FAILED, PaymentStatus.EXPIRED),
            PaymentStatus.AUTHORISED, Set.of(PaymentStatus.CAPTURED, PaymentStatus.CAPTURE_FAILED, PaymentStatus.EXPIRED),
            PaymentStatus.CAPTURED, Set.of(PaymentStatus.SETTLEMENT_PENDING),
            PaymentStatus.SETTLEMENT_PENDING, Set.of(PaymentStatus.SETTLED, PaymentStatus.SETTLEMENT_FAILED),
            PaymentStatus.SETTLED, Set.of(PaymentStatus.REFUND_REQUESTED),
            PaymentStatus.REFUND_REQUESTED, Set.of(PaymentStatus.REFUND_PROCESSING),
            PaymentStatus.REFUND_PROCESSING, Set.of(PaymentStatus.REFUNDED, PaymentStatus.REFUND_REQUESTED)
    );

    public PaymentResponse initiatePayment(String idempotencyKey, PaymentRequest paymentRequest) {
        log.info("Initiating payment: merchantId={}, amount ={} {} idempotencyKey= {}", paymentRequest.merchantId(), paymentRequest.amount(), paymentRequest.currency(), idempotencyKey);
        var cache=idempotencyService.check(idempotencyKey);
        if(cache.isPresent()){
            return cache.get();
        }
        var existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            log.info("Idempotency hit: returning existing payment {}", existing.get().getPaymentId());
            PaymentResponse r=toRespnse(existing.get());
            idempotencyService.store(idempotencyKey,r);
            return r;
        }
        var payment = Payment.builder()
                .paymentId(UUID.randomUUID().toString())
                .idempotencyKey(idempotencyKey)
                .merchantId(paymentRequest.merchantId())
                .bankCode(paymentRequest.bankCode())
                .amount(paymentRequest.amount())
                .currency(paymentRequest.currency())
                .cardLastFour(paymentRequest.cardLastFour())
                .description(paymentRequest.description())
                .status(PaymentStatus.INITIATED)
                .retryCount(0)
                .build();
        var saved = paymentRepository.save(payment);
        PaymentResponse response=toRespnse(saved);
        idempotencyService.store(idempotencyKey,response);
        log.info("Payement created:paymentId={}, status={}, ", saved.getPaymentId(), saved.getStatus());
        return response;
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayementById(String paymentId) {
        log.debug("Fetching payment : payementId={}", paymentId);
        return paymentRepository.findByPaymentId(paymentId)
                .map(this::toRespnse)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    private PaymentResponse toRespnse(Payment payment) {
        return new PaymentResponse(payment.getPaymentId(), payment.getStatus(),
                payment.getAmount(), payment.getCurrency(), payment.getMerchantId(),
                payment.getCreatedAt(), buildMessage(payment));
    }

    private String buildMessage(Payment payment) {
        return switch (payment.getStatus()) {
            case INITIATED -> "Payment initiated successfully. Awaiting authorisation.";
            case AUTHORISED -> "Payment authorised. Ready to capture.";
            case CAPTURED -> "Payment captured. Queued for settlement.";
            case SETTLEMENT_PENDING -> "Payment is pending settlement.";
            case SETTLED -> "Payment settled to merchant account.";
            case REFUND_REQUESTED -> "Refund requested. Processing will begin shortly.";
            case REFUND_PROCESSING -> "Refund is being processed.";
            case REFUNDED -> "Refund completed successfully.";
            case AUTHORISATION_FAILED -> "Authorisation failed: " +
                    (payment.getFailureReason()!=null ? payment.getFailureReason():"Bank declined");
            case CAPTURE_FAILED -> "Capture failed. Please retry.";
            case SETTLEMENT_FAILED -> "Settlement failed. Will be retried automatically.";
            case EXPIRED -> "Payment expired. Please initiate a new payment.";
        };
    }

    @Transactional(readOnly = true)
    public @Nullable List<PaymentResponse> getAllPayment() {
        return paymentRepository.findAll()
                .stream()
                .map(this::toRespnse)
                .toList();
    }

    @Transactional(readOnly = true)
    public @Nullable List<PaymentResponse> getPaymentsByMerchant(String merchId) {
        return paymentRepository.findByMerchantIdOrderByCreatedAtDesc(merchId)
                .stream()
                .map(this::toRespnse)
                .toList();
    }

    public @Nullable PaymentResponse authorisePayment(String paymentId) {
        log.info("Authorizing Payment={}",paymentId);
        var payment=findPaymentOrThrow(paymentId);
        validateTransition(payment.getStatus(), PaymentStatus.AUTHORISED);
        payment.setStatus(PaymentStatus.AUTHORISED);
        var saved = paymentRepository.save(payment);
        log.info("Payment authorized: paymentId={}",paymentId);
        return  toRespnse(saved);
    }

    private void validateTransition(PaymentStatus from, PaymentStatus to) {
        var allowed = VALID_TRANSITIONS.getOrDefault(from, java.util.Set.of());
        if(!allowed.contains(to)){
            throw new InvalidStateTransitionException(from, to);
        }
    }

    private Payment findPaymentOrThrow(String paymentId) {
        return paymentRepository.findByPaymentId(paymentId)
                .orElseThrow(()->new PaymentNotFoundException(paymentId));
    }

    public @Nullable PaymentResponse requestRefund(String paymentId) {
        log.info("Requesting refun: payementId={}",paymentId);
        var payement=findPaymentOrThrow(paymentId);
        validateTransition(payement.getStatus(), PaymentStatus.REFUND_REQUESTED);
        payement.setStatus(PaymentStatus.REFUND_REQUESTED);
        var saved= paymentRepository.save(payement);
        log.info("Refund Requested:paymentId={}", paymentId);
        return toRespnse(saved);
    }

    public @Nullable PaymentResponse getPaymentById(String paymentId) {
        return paymentRepository.findByPaymentId(paymentId)
                .map(this::toRespnse)
                .orElseThrow(()->new PaymentNotFoundException(paymentId));
    }

    public @Nullable PaymentResponse capturePayment(String paymentId) {
        log.info("Capturing Payment: paymentId ={}", paymentId);
        var payment= findPaymentOrThrow(paymentId);
        validateTransition(payment.getStatus(), PaymentStatus.CAPTURED);
        payment.setStatus(PaymentStatus.CAPTURED);
        var saved= paymentRepository.save(payment);
        log.info("Payment Captured: payementId={}", paymentId);
        return  toRespnse(saved);
    }
}
