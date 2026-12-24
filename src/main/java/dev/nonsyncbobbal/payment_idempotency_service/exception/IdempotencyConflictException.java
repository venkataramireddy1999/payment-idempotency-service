package dev.nonsyncbobbal.payment_idempotency_service.exception;

public class IdempotencyConflictException
        extends RuntimeException {

    public IdempotencyConflictException(String message) {

        super(message);
    }
}