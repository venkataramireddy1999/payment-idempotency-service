package dev.nonsyncbobbal.payment_idempotency_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
public class PaymentRetryExhaustedException
        extends RuntimeException {

    public PaymentRetryExhaustedException(
            String message,
            Throwable cause) {

        super(message, cause);
    }
}