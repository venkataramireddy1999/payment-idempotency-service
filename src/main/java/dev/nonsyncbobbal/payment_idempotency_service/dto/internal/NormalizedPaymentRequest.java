package dev.nonsyncbobbal.payment_idempotency_service.dto.internal;

import java.math.BigDecimal;

public record NormalizedPaymentRequest(

        Long walletId,

        BigDecimal amount,

        String description

) {
}