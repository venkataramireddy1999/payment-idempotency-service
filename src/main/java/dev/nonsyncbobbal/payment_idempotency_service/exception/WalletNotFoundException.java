package dev.nonsyncbobbal.payment_idempotency_service.exception;

public class WalletNotFoundException
        extends RuntimeException {

    public WalletNotFoundException(Long walletId) {

        super("Wallet not found with id: " + walletId);
    }
}