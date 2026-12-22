package dev.nonsyncbobbal.payment_idempotency_service.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record WalletRequest(

        @NotBlank(message = "Customer name is required")
        @Size(
                max = 100,
                message = "Customer name cannot exceed 100 characters"
        )
        String customerName,

        @NotNull(message = "Initial balance is required")
        @PositiveOrZero(
                message = "Initial balance cannot be negative"
        )
        @Digits(
                integer = 17,
                fraction = 2,
                message = "Balance must have at most 17 integer digits and 2 decimal places"
        )
        BigDecimal initialBalance

) {
}