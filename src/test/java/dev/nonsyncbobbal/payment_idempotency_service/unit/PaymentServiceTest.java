package dev.nonsyncbobbal.payment_idempotency_service.unit;


import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletResponse;
import dev.nonsyncbobbal.payment_idempotency_service.entity.IdempotencyRecord;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Payment;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;
import dev.nonsyncbobbal.payment_idempotency_service.enums.IdempotencyStatus;
import dev.nonsyncbobbal.payment_idempotency_service.enums.PaymentStatus;
import dev.nonsyncbobbal.payment_idempotency_service.exception.IdempotencyConflictException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.InsufficientBalanceException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.WalletNotFoundException;
import dev.nonsyncbobbal.payment_idempotency_service.repository.IdempotencyRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.PaymentRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.WalletRepository;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;
import dev.nonsyncbobbal.payment_idempotency_service.util.RequestHashUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private IdempotencyRepository idempotencyRepository;

    @InjectMocks
    private PaymentService paymentService;

    private Wallet wallet;

    private PaymentRequest request;

    private static final String KEY = "TEST-001";

    @BeforeEach
    void setUp() {

        ReflectionTestUtils.setField(
                paymentService,
                "retentionHours",
                168L
        );

        wallet = Wallet.builder()
                .id(1L)
                .customerName("Rami")
                .balance(new BigDecimal("10000.00"))
                .version(0L)
                .createdAt(LocalDateTime.now())
                .build();

        request = new PaymentRequest(
                1L,
                new BigDecimal("1000.00"),
                "Electricity bill"
        );
    }

    // Add the following test methods here
    @Test
    void shouldCreateWalletSuccessfully() {

        WalletRequest walletRequest = new WalletRequest(
                "Rami",
                new BigDecimal("10000")
        );

        when(walletRepository.save(any(Wallet.class)))
                .thenReturn(wallet);

        WalletResponse response =
                paymentService.createWallet(walletRequest);

        assertThat(response.id()).isEqualTo(1L);

        assertThat(response.customerName()).isEqualTo("Rami");

        assertThat(response.balance())
                .isEqualByComparingTo("10000.00");

        verify(walletRepository, times(1))
                .save(any(Wallet.class));
    }

    @Test
    void shouldReturnWalletWhenWalletExists() {

        when(walletRepository.findById(1L))
                .thenReturn(Optional.of(wallet));

        WalletResponse response =
                paymentService.getWalletById(1L);

        assertThat(response.id()).isEqualTo(1L);

        assertThat(response.balance())
                .isEqualByComparingTo("10000");

        verify(walletRepository).findById(1L);
    }

    @Test
    void shouldThrowExceptionWhenWalletDoesNotExist() {

        when(walletRepository.findById(999L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(
                () -> paymentService.getWalletById(999L)
        )
                .isInstanceOf(WalletNotFoundException.class)
                .hasMessageContaining("999");

        verify(walletRepository).findById(999L);
    }

    @Test
    void shouldProcessPaymentSuccessfully() {

        IdempotencyRecord record = IdempotencyRecord.builder()
                .id(1L)
                .wallet(wallet)
                .idempotencyKey(KEY)
                .hashVersion(2)
                .requestHash(
                        RequestHashUtil.generateHash(request, 2)
                )
                .status(IdempotencyStatus.PROCESSING)
                .build();

        when(walletRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(wallet));

        when(idempotencyRepository.claimIdempotencyKey(
                eq(1L),
                eq(KEY),
                anyString(),
                eq(2),
                eq(168L)
        )).thenReturn(1);

        when(idempotencyRepository
                .findByWallet_IdAndIdempotencyKey(1L, KEY))
                .thenReturn(Optional.of(record));

        when(paymentRepository.save(any(Payment.class)))
                .thenAnswer(invocation -> {

                    Payment payment = invocation.getArgument(0);

                    payment.setId(101L);

                    payment.setCreatedAt(LocalDateTime.now());

                    return payment;
                });

        PaymentResponse response =
                paymentService.processPayment(request, KEY);

        assertThat(response.paymentId()).isEqualTo(101L);

        assertThat(response.walletId()).isEqualTo(1L);

        assertThat(response.status())
                .isEqualTo(PaymentStatus.SUCCESS);

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("9000.00");

        assertThat(record.getStatus())
                .isEqualTo(IdempotencyStatus.COMPLETED);

        assertThat(record.getPayment().getId())
                .isEqualTo(101L);

        verify(paymentRepository, times(1))
                .save(any(Payment.class));
    }

    @Test
    void shouldRejectPaymentWhenBalanceIsInsufficient() {

        wallet.setBalance(new BigDecimal("500.00"));

        IdempotencyRecord record = IdempotencyRecord.builder()
                .wallet(wallet)
                .idempotencyKey(KEY)
                .hashVersion(2)
                .status(IdempotencyStatus.PROCESSING)
                .build();

        when(walletRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(wallet));

        when(idempotencyRepository.claimIdempotencyKey(
                eq(1L),
                eq(KEY),
                anyString(),
                eq(2),
                eq(168L)
        )).thenReturn(1);

        when(idempotencyRepository
                .findByWallet_IdAndIdempotencyKey(1L, KEY))
                .thenReturn(Optional.of(record));

        assertThatThrownBy(
                () -> paymentService.processPayment(request, KEY)
        ).isInstanceOf(InsufficientBalanceException.class);

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("500.00");

        verify(paymentRepository, never())
                .save(any(Payment.class));
    }

    @Test
    void shouldReturnExistingPaymentForDuplicateRequest() {

        wallet.setBalance(new BigDecimal("9000.00"));

        Payment existingPayment = Payment.builder()
                .id(101L)
                .wallet(wallet)
                .amount(new BigDecimal("1000.00"))
                .description("Electricity bill")
                .status(PaymentStatus.SUCCESS)
                .createdAt(LocalDateTime.now())
                .build();

        IdempotencyRecord record = IdempotencyRecord.builder()
                .wallet(wallet)
                .idempotencyKey(KEY)
                .hashVersion(2)
                .requestHash(
                        RequestHashUtil.generateHash(request, 2)
                )
                .status(IdempotencyStatus.COMPLETED)
                .payment(existingPayment)
                .build();

        when(walletRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(wallet));

        when(idempotencyRepository.claimIdempotencyKey(
                eq(1L),
                eq(KEY),
                anyString(),
                eq(2),
                eq(168L)
        )).thenReturn(0);

        when(idempotencyRepository
                .findByWallet_IdAndIdempotencyKey(1L, KEY))
                .thenReturn(Optional.of(record));

        PaymentResponse response =
                paymentService.processPayment(request, KEY);

        assertThat(response.paymentId()).isEqualTo(101L);

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("9000.00");

        verify(paymentRepository, never())
                .save(any(Payment.class));
    }

    @Test
    void shouldRejectSameKeyWithDifferentPayload() {

        IdempotencyRecord record = IdempotencyRecord.builder()
                .wallet(wallet)
                .idempotencyKey(KEY)
                .hashVersion(2)
                .requestHash(
                        RequestHashUtil.generateHash(request, 2)
                )
                .status(IdempotencyStatus.COMPLETED)
                .build();

        PaymentRequest changedRequest = new PaymentRequest(
                1L,
                new BigDecimal("5000"),
                "Electricity bill"
        );

        when(walletRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(wallet));

        when(idempotencyRepository.claimIdempotencyKey(
                eq(1L),
                eq(KEY),
                anyString(),
                eq(2),
                eq(168L)
        )).thenReturn(0);

        when(idempotencyRepository
                .findByWallet_IdAndIdempotencyKey(1L, KEY))
                .thenReturn(Optional.of(record));

        assertThatThrownBy(
                () -> paymentService.processPayment(
                        changedRequest,
                        KEY
                )
        ).isInstanceOf(IdempotencyConflictException.class);

        verify(paymentRepository, never())
                .save(any(Payment.class));
    }
}