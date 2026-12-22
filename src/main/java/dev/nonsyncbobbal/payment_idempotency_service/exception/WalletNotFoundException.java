package dev.nonsyncbobbal.payment_idempotency_service.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class WalletNotFoundException
        extends RuntimeException {

    public WalletNotFoundException(Long walletId) {

        super("Wallet not found with id: " + walletId);
    }
}