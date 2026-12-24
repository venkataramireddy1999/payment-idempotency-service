package dev.nonsyncbobbal.payment_idempotency_service.unit;


import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.enums.PaymentStatus;
import dev.nonsyncbobbal.payment_idempotency_service.exception.InsufficientBalanceException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.PaymentRetryExhaustedException;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentRetryService;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.CannotAcquireLockException;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentRetryServiceTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentRetryService paymentRetryService;

    private final PaymentRequest request =
            new PaymentRequest(
                    1L,
                    new BigDecimal("1000"),
                    "Electricity bill"
            );

    private static final String KEY = "RETRY-001";

    @Test
    void shouldRetryAndEventuallySucceed() {

        PaymentResponse expected = new PaymentResponse(
                101L,
                1L,
                new BigDecimal("1000"),
                "Electricity bill",
                PaymentStatus.SUCCESS,
                LocalDateTime.now()
        );

        when(paymentService.processPayment(request, KEY))
                .thenThrow(
                        new CannotAcquireLockException(
                                "Lock unavailable"
                        )
                )
                .thenReturn(expected);

        PaymentResponse actual =
                paymentRetryService.processPaymentWithRetry(
                        request,
                        KEY
                );

        assertThat(actual).isEqualTo(expected);

        verify(paymentService, times(2))
                .processPayment(request, KEY);
    }

    @Test
    void shouldStopAfterMaximumAttempts() {

        when(paymentService.processPayment(request, KEY))
                .thenThrow(
                        new CannotAcquireLockException(
                                "Lock unavailable"
                        )
                );

        assertThatThrownBy(
                () -> paymentRetryService.processPaymentWithRetry(
                        request,
                        KEY
                )
        ).isInstanceOf(PaymentRetryExhaustedException.class);

        verify(paymentService, times(5))
                .processPayment(request, KEY);
    }

    @Test
    void shouldNotRetryInsufficientBalance() {

        when(paymentService.processPayment(request, KEY))
                .thenThrow(
                        new InsufficientBalanceException(1L)
                );

        assertThatThrownBy(
                () -> paymentRetryService.processPaymentWithRetry(
                        request,
                        KEY
                )
        ).isInstanceOf(InsufficientBalanceException.class);

        verify(paymentService, times(1))
                .processPayment(request, KEY);
    }
}