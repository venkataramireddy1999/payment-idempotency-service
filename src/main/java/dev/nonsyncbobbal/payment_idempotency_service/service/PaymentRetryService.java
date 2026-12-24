package dev.nonsyncbobbal.payment_idempotency_service.service;


import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.exception.PaymentRetryExhaustedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;

import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentRetryService {

    private final PaymentService paymentService;

    private static final int MAX_ATTEMPTS = 5;

    private static final long INITIAL_DELAY_MS = 50;

    private static final long MAX_DELAY_MS = 1000;

    public PaymentResponse processPaymentWithRetry(
            PaymentRequest request,
            String idempotencyKey) {

        for (int attempt = 1;
             attempt <= MAX_ATTEMPTS;
             attempt++) {

            try {

                PaymentResponse response =
                        paymentService.processPayment(
                                request,
                                idempotencyKey
                        );

                log.info(
                        "Payment request completed. paymentId={}, walletId={}, attempt={}",
                        response.paymentId(),
                        response.walletId(),
                        attempt
                );

                return response;

            } catch (OptimisticLockingFailureException |
                     PessimisticLockingFailureException ex) {

                log.warn(
                        "Optimistic locking conflict for wallet {}. Attempt {} of {}",
                        request.walletId(),
                        attempt,
                        MAX_ATTEMPTS
                );

                if (attempt == MAX_ATTEMPTS) {

                    throw new PaymentRetryExhaustedException(
                            "Payment could not complete due to concurrent updates",
                            ex
                    );
                }

                waitBeforeRetry(attempt);
            }
        }

        throw new IllegalStateException(
                "Unexpected retry state"
        );
    }

    private void waitBeforeRetry(int attempt) {

        long exponentialDelay = Math.min(
                INITIAL_DELAY_MS * (1L << (attempt - 1)),
                MAX_DELAY_MS
        );

        long delay = ThreadLocalRandom.current()
                .nextLong(
                        exponentialDelay / 2,
                        exponentialDelay + 1
                );

        try {

            Thread.sleep(delay);

        } catch (InterruptedException ex) {

            Thread.currentThread().interrupt();

            throw new PaymentRetryExhaustedException(
                    "Payment retry interrupted",
                    ex
            );
        }
    }
}