package com.paygateway.payment.service;

import com.paygateway.common.PaymentStatus;
import com.paygateway.common.dto.PaymentRequest;
import com.paygateway.payment.entity.Payment;
import com.paygateway.payment.exception.InvalidStateTransitionException;
import com.paygateway.payment.exception.PaymentNotFoundException;
import com.paygateway.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * PaymentServiceTest — unit tests for PaymentService business logic.
 *
 * ── UNIT TEST vs INTEGRATION TEST ────────────────────────────────────────
 *
 * Unit test (this file):
 *   - Tests ONE class in isolation
 *   - All dependencies (PaymentRepository) are MOCKED
 *   - No Spring context, no database, no network
 *   - Runs in milliseconds
 *   - Tests business rules and edge cases
 *
 * Integration test (added later):
 *   - Tests the whole stack (controller → service → DB)
 *   - Uses @SpringBootTest + real or embedded DB
 *   - Slower (seconds)
 *
 * ── MOCKITO ──────────────────────────────────────────────────────────────
 *
 * @Mock         = create a fake PaymentRepository — no real DB calls
 * @InjectMocks  = create PaymentService and inject the mocked repo into it
 * when(...).thenReturn(...) = define what the mock returns
 * verify(...)   = assert the mock was called with specific arguments
 *
 * ── ASSERTJ ──────────────────────────────────────────────────────────────
 *
 * assertThat(value).isEqualTo(expected)
 * assertThat(value).isNotNull()
 * assertThatThrownBy(() -> service.method()).isInstanceOf(ExceptionClass.class)
 *
 * More readable than JUnit's assertEquals. Better error messages.
 *
 * ── @Nested ───────────────────────────────────────────────────────────────
 *
 * Groups related tests together. @DisplayName gives readable test names.
 * IntelliJ and Surefire reports show nested names like:
 *   "initiatePayment > when idempotency key already exists > should return existing payment"
 */
@ExtendWith(MockitoExtension.class)   // activates Mockito without Spring context
@DisplayName("PaymentService")
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private PaymentService paymentService;

    // ── Test fixtures ─────────────────────────────────────────────────────

    private PaymentRequest validRequest;
    private String idempotencyKey;
    private Payment initiatedPayment;

    @BeforeEach
    void setUp() {
        idempotencyKey = UUID.randomUUID().toString();

        validRequest = new PaymentRequest(
                "MERC_001",
                new BigDecimal("1500.00"),
                "INR",
                "HDFC",
                "4242",
                "Order #ORD-789"
        );

        initiatedPayment = Payment.builder()
                .id(1L)
                .paymentId(UUID.randomUUID().toString())
                .idempotencyKey(idempotencyKey)
                .merchantId("MERC_001")
                .amount(new BigDecimal("1500.00"))
                .currency("INR")
                .bankCode("HDFC")
                .cardLastFour("4242")
                .status(PaymentStatus.INITIATED)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .retryCount(0)
                .build();
    }

    // ── initiatePayment tests ─────────────────────────────────────────────

    @Nested
    @DisplayName("initiatePayment")
    class InitiatePayment {

        @Test
        @DisplayName("should create new payment when idempotency key is new")
        void shouldCreateNewPayment() {
            // ARRANGE
            // Mock: no existing payment for this key
            when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                    .thenReturn(Optional.empty());
            // Mock: save returns the payment (with generated ID)
            when(paymentRepository.save(any(Payment.class)))
                    .thenReturn(initiatedPayment);

            // ACT
            var response = paymentService.initiatePayment(idempotencyKey, validRequest);

            // ASSERT
            assertThat(response).isNotNull();
            assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.INITIATED);
            assertThat(response.amount()).isEqualByComparingTo("1500.00");
            assertThat(response.currency()).isEqualTo("INR");
            assertThat(response.merchantId()).isEqualTo("MERC_001");

            // Verify the repository was called correctly
            verify(paymentRepository).findByIdempotencyKey(idempotencyKey);
            verify(paymentRepository).save(any(Payment.class));
        }

        @Test
        @DisplayName("should return existing payment when idempotency key already exists")
        void shouldReturnExistingPaymentOnDuplicateKey() {
            // ARRANGE
            // Mock: existing payment found for this key
            when(paymentRepository.findByIdempotencyKey(idempotencyKey))
                    .thenReturn(Optional.of(initiatedPayment));

            // ACT
            var response = paymentService.initiatePayment(idempotencyKey, validRequest);

            // ASSERT
            assertThat(response.paymentId()).isEqualTo(initiatedPayment.getPaymentId());
            assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.INITIATED);

            // CRITICAL: verify save was NOT called — no duplicate insert
            verify(paymentRepository, never()).save(any());
        }

        @Test
        @DisplayName("should set status to INITIATED on new payment")
        void shouldSetStatusToInitiated() {
            when(paymentRepository.findByIdempotencyKey(any())).thenReturn(Optional.empty());
            when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> {
                Payment p = invocation.getArgument(0);
                // Verify the payment being saved has correct status
                assertThat(p.getStatus()).isEqualTo(PaymentStatus.INITIATED);
                assertThat(p.getPaymentId()).isNotNull(); // UUID was generated
                return initiatedPayment;
            });

            paymentService.initiatePayment(idempotencyKey, validRequest);

            verify(paymentRepository).save(any(Payment.class));
        }
    }

    // ── getPaymentById tests ──────────────────────────────────────────────

    @Nested
    @DisplayName("getPaymentById")
    class GetPaymentById {

        @Test
        @DisplayName("should return payment when found")
        void shouldReturnPaymentWhenFound() {
            when(paymentRepository.findByPaymentId(initiatedPayment.getPaymentId()))
                    .thenReturn(Optional.of(initiatedPayment));

            var response = paymentService.getPaymentById(initiatedPayment.getPaymentId());

            assertThat(response).isNotNull();
            assertThat(response.paymentId()).isEqualTo(initiatedPayment.getPaymentId());
        }

        @Test
        @DisplayName("should throw PaymentNotFoundException when payment does not exist")
        void shouldThrowWhenNotFound() {
            var unknownId = "non-existent-id";
            when(paymentRepository.findByPaymentId(unknownId))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> paymentService.getPaymentById(unknownId))
                    .isInstanceOf(PaymentNotFoundException.class)
                    .hasMessageContaining(unknownId);
        }
    }

    // ── authorisePayment tests ────────────────────────────────────────────

    @Nested
    @DisplayName("authorisePayment")
    class AuthorisePayment {

        @Test
        @DisplayName("should move INITIATED → AUTHORISED")
        void shouldAuthoriseInitiatedPayment() {
            when(paymentRepository.findByPaymentId(initiatedPayment.getPaymentId()))
                    .thenReturn(Optional.of(initiatedPayment));
            when(paymentRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            var response = paymentService.authorisePayment(initiatedPayment.getPaymentId());

            assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.AUTHORISED);
        }

        @Test
        @DisplayName("should throw InvalidStateTransitionException when already SETTLED")
        void shouldThrowOnInvalidTransition() {
            var settledPayment = Payment.builder()
                    .paymentId(UUID.randomUUID().toString())
                    .status(PaymentStatus.SETTLED)   // already settled
                    .amount(new BigDecimal("1500.00"))
                    .currency("INR")
                    .merchantId("MERC_001")
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(paymentRepository.findByPaymentId(settledPayment.getPaymentId()))
                    .thenReturn(Optional.of(settledPayment));

            // Trying to authorise a SETTLED payment should throw
            assertThatThrownBy(() ->
                    paymentService.authorisePayment(settledPayment.getPaymentId()))
                    .isInstanceOf(InvalidStateTransitionException.class)
                    .hasMessageContaining("SETTLED");
        }
    }

    // ── capturePayment tests ──────────────────────────────────────────────

    @Nested
    @DisplayName("capturePayment")
    class CapturePayment {

        @Test
        @DisplayName("should move AUTHORISED → CAPTURED")
        void shouldCaptureAuthorisedPayment() {
            var authorisedPayment = Payment.builder()
                    .paymentId(UUID.randomUUID().toString())
                    .status(PaymentStatus.AUTHORISED)
                    .amount(new BigDecimal("1500.00"))
                    .currency("INR")
                    .merchantId("MERC_001")
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(paymentRepository.findByPaymentId(authorisedPayment.getPaymentId()))
                    .thenReturn(Optional.of(authorisedPayment));
            when(paymentRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            var response = paymentService.capturePayment(authorisedPayment.getPaymentId());

            assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.CAPTURED);
        }

        @Test
        @DisplayName("should throw when trying to capture an INITIATED (not authorised) payment")
        void shouldThrowWhenCapturingInitiatedPayment() {
            when(paymentRepository.findByPaymentId(initiatedPayment.getPaymentId()))
                    .thenReturn(Optional.of(initiatedPayment));

            // INITIATED → CAPTURED is not allowed (must go through AUTHORISED)
            assertThatThrownBy(() ->
                    paymentService.capturePayment(initiatedPayment.getPaymentId()))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }

    // ── requestRefund tests ───────────────────────────────────────────────

    @Nested
    @DisplayName("requestRefund")
    class RequestRefund {

        @Test
        @DisplayName("should move SETTLED → REFUND_REQUESTED")
        void shouldRequestRefundOnSettledPayment() {
            var settledPayment = Payment.builder()
                    .paymentId(UUID.randomUUID().toString())
                    .status(PaymentStatus.SETTLED)
                    .amount(new BigDecimal("1500.00"))
                    .currency("INR")
                    .merchantId("MERC_001")
                    .createdAt(Instant.now())
                    .updatedAt(Instant.now())
                    .build();

            when(paymentRepository.findByPaymentId(settledPayment.getPaymentId()))
                    .thenReturn(Optional.of(settledPayment));
            when(paymentRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            var response = paymentService.requestRefund(settledPayment.getPaymentId());

            assertThat(response.paymentStatus()).isEqualTo(PaymentStatus.REFUND_REQUESTED);
        }

        @Test
        @DisplayName("should throw when refunding a non-SETTLED payment")
        void shouldThrowWhenRefundingNonSettledPayment() {
            when(paymentRepository.findByPaymentId(initiatedPayment.getPaymentId()))
                    .thenReturn(Optional.of(initiatedPayment));

            assertThatThrownBy(() ->
                    paymentService.requestRefund(initiatedPayment.getPaymentId()))
                    .isInstanceOf(InvalidStateTransitionException.class);
        }
    }
}
