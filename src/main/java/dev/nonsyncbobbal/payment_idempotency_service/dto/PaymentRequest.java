package dev.nonsyncbobbal.payment_idempotency_service.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PaymentRequest(

        @NotNull(message = "Wallet ID is required")
        @Positive(message = "Wallet ID must be positive")
        Long walletId,

        @NotNull(message = "Payment amount is required")
        @Positive(message = "Payment amount must be greater than zero")
        @Digits(
                integer = 17,
                fraction = 2,
                message = "Invalid payment amount"
        )
        BigDecimal amount,

        @NotBlank(message = "Payment description is required")
        @Size(
                max = 255,
                message = "Description cannot exceed 255 characters"
        )
        String description

) {
}