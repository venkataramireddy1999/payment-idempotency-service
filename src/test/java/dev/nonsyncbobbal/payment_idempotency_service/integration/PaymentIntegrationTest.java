package dev.nonsyncbobbal.payment_idempotency_service.integration;

import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;
import dev.nonsyncbobbal.payment_idempotency_service.exception.IdempotencyConflictException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.InsufficientBalanceException;
import dev.nonsyncbobbal.payment_idempotency_service.repository.IdempotencyRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.PaymentRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.WalletRepository;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class PaymentIntegrationTest {

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private IdempotencyRepository idempotencyRepository;

    private Long walletId;

    private String key;

    @BeforeEach
    void setUp() {

        WalletRequest walletRequest = new WalletRequest(
                "Integration Test",
                new BigDecimal("10000.00")
        );

        walletId = paymentService
                .createWallet(walletRequest)
                .id();

        key = UUID.randomUUID().toString();
    }

    // Add the following integration tests

    @Test
    void shouldDeductBalanceOnlyOnceForDuplicateRequests() {

        PaymentRequest request = new PaymentRequest(
                walletId,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        PaymentResponse first =
                paymentService.processPayment(request, key);

        PaymentResponse second =
                paymentService.processPayment(request, key);

        PaymentResponse third =
                paymentService.processPayment(request, key);

        assertThat(second.paymentId())
                .isEqualTo(first.paymentId());

        assertThat(third.paymentId())
                .isEqualTo(first.paymentId());

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("9000");

        assertThat(wallet.getVersion())
                .isEqualTo(1L);

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(1);
    }

    @Test
    void shouldRejectChangedPayloadForExistingKey() {

        PaymentRequest original = new PaymentRequest(
                walletId,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        PaymentRequest changed = new PaymentRequest(
                walletId,
                new BigDecimal("5000"),
                "Electricity bill"
        );

        paymentService.processPayment(original, key);

        assertThatThrownBy(
                () -> paymentService.processPayment(changed, key)
        ).isInstanceOf(IdempotencyConflictException.class);

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("9000");

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(1);
    }

    @Test
    void shouldAllowSamePayloadWithDifferentKeys() {

        PaymentRequest request = new PaymentRequest(
                walletId,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        PaymentResponse first =
                paymentService.processPayment(
                        request,
                        "KEY-001"
                );

        PaymentResponse second =
                paymentService.processPayment(
                        request,
                        "KEY-002"
                );

        assertThat(first.paymentId())
                .isNotEqualTo(second.paymentId());

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("8000");

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(2);
    }

    @Test
    void shouldRollbackIdempotencyRecordWhenPaymentFails() {

        PaymentRequest request = new PaymentRequest(
                walletId,
                new BigDecimal("20000"),
                "Laptop purchase"
        );

        assertThatThrownBy(
                () -> paymentService.processPayment(request, key)
        ).isInstanceOf(InsufficientBalanceException.class);

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("10000");

        assertThat(wallet.getVersion())
                .isEqualTo(0L);

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .isEmpty();

        assertThat(
                idempotencyRepository
                        .findByWallet_IdAndIdempotencyKey(
                                walletId,
                                key
                        )
        ).isEmpty();
    }
}