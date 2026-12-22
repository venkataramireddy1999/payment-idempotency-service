package dev.nonsyncbobbal.payment_idempotency_service.repository;

import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletRepository
        extends JpaRepository<Wallet, Long> {

}