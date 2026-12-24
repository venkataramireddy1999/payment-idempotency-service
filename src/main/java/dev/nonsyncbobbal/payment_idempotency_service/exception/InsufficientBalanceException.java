package dev.nonsyncbobbal.payment_idempotency_service.exception;

public class InsufficientBalanceException
        extends RuntimeException {

    public InsufficientBalanceException(Long walletId) {

        super("Insufficient balance for wallet ID: " + walletId);
    }
}