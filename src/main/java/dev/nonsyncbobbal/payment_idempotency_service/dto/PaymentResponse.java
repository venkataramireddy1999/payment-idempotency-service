package dev.nonsyncbobbal.payment_idempotency_service.dto;

import dev.nonsyncbobbal.payment_idempotency_service.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(

        Long paymentId,

        Long walletId,

        BigDecimal amount,

        String description,

        PaymentStatus status,

        LocalDateTime createdAt

) {
}