package dev.nonsyncbobbal.payment_idempotency_service.exception;

public class PaymentRetryExhaustedException
        extends RuntimeException {

    public PaymentRetryExhaustedException(
            String message,
            Throwable cause) {

        super(message, cause);
    }
}