package dev.nonsyncbobbal.payment_idempotency_service.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    WALLET_NOT_FOUND(
            "WALLET_001",
            "Wallet Not Found",
            HttpStatus.NOT_FOUND,
            false
    ),

    PAYMENT_NOT_FOUND(
            "PAYMENT_001",
            "Payment Not Found",
            HttpStatus.NOT_FOUND,
            false
    ),

    INSUFFICIENT_BALANCE(
            "PAYMENT_002",
            "Insufficient Balance",
            HttpStatus.UNPROCESSABLE_ENTITY,
            false
    ),

    PAYMENT_RETRY_EXHAUSTED(
            "PAYMENT_003",
            "Payment Temporarily Unavailable",
            HttpStatus.SERVICE_UNAVAILABLE,
            true
    ),

    IDEMPOTENCY_CONFLICT(
            "IDEMPOTENCY_001",
            "Idempotency Conflict",
            HttpStatus.CONFLICT,
            false
    ),

    MISSING_IDEMPOTENCY_KEY(
            "IDEMPOTENCY_002",
            "Missing Idempotency Key",
            HttpStatus.BAD_REQUEST,
            false
    ),

    VALIDATION_FAILED(
            "VALIDATION_001",
            "Request Validation Failed",
            HttpStatus.BAD_REQUEST,
            false
    ),

    INVALID_JSON(
            "VALIDATION_002",
            "Invalid JSON Request",
            HttpStatus.BAD_REQUEST,
            false
    ),

    INVALID_PARAMETER(
            "VALIDATION_003",
            "Invalid Request Parameter",
            HttpStatus.BAD_REQUEST,
            false
    ),

    DATABASE_LOCK_CONFLICT(
            "DATABASE_001",
            "Database Lock Conflict",
            HttpStatus.SERVICE_UNAVAILABLE,
            true
    ),

    DATA_INTEGRITY_VIOLATION(
            "DATABASE_002",
            "Data Integrity Conflict",
            HttpStatus.CONFLICT,
            false
    ),

    INTERNAL_SERVER_ERROR(
            "SYSTEM_001",
            "Internal Server Error",
            HttpStatus.INTERNAL_SERVER_ERROR,
            false
    );

    private final String code;

    private final String title;

    private final HttpStatus status;

    private final boolean retryable;
}