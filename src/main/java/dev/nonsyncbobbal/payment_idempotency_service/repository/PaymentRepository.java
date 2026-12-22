package dev.nonsyncbobbal.payment_idempotency_service.repository;

import dev.nonsyncbobbal.payment_idempotency_service.entity.Payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository
        extends JpaRepository<Payment, Long> {

    List<Payment> findByWallet_Id(Long walletId);

}