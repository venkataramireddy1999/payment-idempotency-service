package dev.nonsyncbobbal.payment_idempotency_service.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record WalletResponse(

        Long id,

        String customerName,

        BigDecimal balance,

        LocalDateTime createdAt

) {
}