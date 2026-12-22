package dev.nonsyncbobbal.payment_idempotency_service.service;

import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletResponse;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;
import dev.nonsyncbobbal.payment_idempotency_service.exception.WalletNotFoundException;
import dev.nonsyncbobbal.payment_idempotency_service.repository.WalletRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final WalletRepository walletRepository;

    @Transactional
    public WalletResponse createWallet(WalletRequest request) {

        Wallet wallet = Wallet.builder()
                .customerName(request.customerName().strip())
                .balance(
                        request.initialBalance()
                                .setScale(2, RoundingMode.UNNECESSARY)
                )
                .build();

        Wallet savedWallet = walletRepository.save(wallet);

        return mapToWalletResponse(savedWallet);
    }

    @Transactional(readOnly = true)
    public WalletResponse getWalletById(Long walletId) {

        Wallet wallet = walletRepository.findById(walletId)
                .orElseThrow(
                        () -> new WalletNotFoundException(walletId)
                );

        return mapToWalletResponse(wallet);
    }

    private WalletResponse mapToWalletResponse(Wallet wallet) {

        return new WalletResponse(
                wallet.getId(),
                wallet.getCustomerName(),
                wallet.getBalance(),
                wallet.getCreatedAt()
        );
    }
}