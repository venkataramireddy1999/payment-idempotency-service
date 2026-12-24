package dev.nonsyncbobbal.payment_idempotency_service.exception;



import dev.nonsyncbobbal.payment_idempotency_service.filter.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;

import lombok.extern.slf4j.Slf4j;

import org.slf4j.MDC;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import org.springframework.http.converter
        .HttpMessageNotReadableException;

import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import org.springframework.web.server.ResponseStatusException;

import org.springframework.web.servlet.mvc.method.annotation
        .ResponseEntityExceptionHandler;

import org.springframework.beans.TypeMismatchException;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler
        extends ResponseEntityExceptionHandler {

    // Add the following methods here
    private ProblemDetail buildProblem(
            ErrorCode errorCode,
            String message,
            HttpServletRequest request) {

        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(
                        errorCode.getStatus(),
                        message
                );

        problem.setTitle(errorCode.getTitle());

        String problemType = errorCode.getCode()
                .toLowerCase(Locale.ROOT)
                .replace('_', '-');

        problem.setType(
                URI.create("urn:payment:error:" + problemType)
        );

        problem.setInstance(
                URI.create(request.getRequestURI())
        );

        problem.setProperty(
                "errorCode",
                errorCode.getCode()
        );

        problem.setProperty(
                "timestamp",
                Instant.now()
        );

        problem.setProperty(
                "correlationId",
                MDC.get(CorrelationIdFilter.MDC_KEY)
        );

        problem.setProperty(
                "retryable",
                errorCode.isRetryable()
        );

        return problem;
    }

    private ResponseEntity<ProblemDetail> buildResponse(
            ErrorCode errorCode,
            String message,
            HttpServletRequest request) {

        ProblemDetail problem = buildProblem(
                errorCode,
                message,
                request
        );

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(
                MediaType.APPLICATION_PROBLEM_JSON
        );

        if (errorCode.isRetryable()) {

            headers.set(HttpHeaders.RETRY_AFTER, "2");
        }

        return new ResponseEntity<>(
                problem,
                headers,
                errorCode.getStatus()
        );
    }

    @ExceptionHandler(WalletNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleWalletNotFound(
            WalletNotFoundException ex,
            HttpServletRequest request) {

        log.warn("Wallet lookup failed: {}", ex.getMessage());

        return buildResponse(
                ErrorCode.WALLET_NOT_FOUND,
                ex.getMessage(),
                request
        );
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handlePaymentNotFound(
            PaymentNotFoundException ex,
            HttpServletRequest request) {

        log.warn("Payment lookup failed: {}", ex.getMessage());

        return buildResponse(
                ErrorCode.PAYMENT_NOT_FOUND,
                ex.getMessage(),
                request
        );
    }

    @ExceptionHandler(InsufficientBalanceException.class)
    public ResponseEntity<ProblemDetail> handleInsufficientBalance(
            InsufficientBalanceException ex,
            HttpServletRequest request) {

        log.warn("Payment rejected due to insufficient balance");

        return buildResponse(
                ErrorCode.INSUFFICIENT_BALANCE,
                "The wallet has insufficient balance.",
                request
        );
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ProblemDetail> handleIdempotencyConflict(
            IdempotencyConflictException ex,
            HttpServletRequest request) {

        log.warn("Idempotency conflict: {}", ex.getMessage());

        return buildResponse(
                ErrorCode.IDEMPOTENCY_CONFLICT,
                ex.getMessage(),
                request
        );
    }

    @ExceptionHandler(PaymentRetryExhaustedException.class)
    public ResponseEntity<ProblemDetail> handleRetryExhausted(
            PaymentRetryExhaustedException ex,
            HttpServletRequest request) {

        log.error("Payment retries exhausted", ex);

        return buildResponse(
                ErrorCode.PAYMENT_RETRY_EXHAUSTED,
                "Payment processing is temporarily unavailable. "
                        + "Retry using the same idempotency key.",
                request
        );
    }

    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            PessimisticLockingFailureException.class
    })
    public ResponseEntity<ProblemDetail> handleLockingFailure(
            RuntimeException ex,
            HttpServletRequest request) {

        log.error("Database locking failure", ex);

        return buildResponse(
                ErrorCode.DATABASE_LOCK_CONFLICT,
                "The requested resource is temporarily busy. "
                        + "Retry using the same idempotency key.",
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request) {

        log.error("Database integrity constraint violation", ex);

        return buildResponse(
                ErrorCode.DATA_INTEGRITY_VIOLATION,
                "The operation conflicts with existing data.",
                request
        );
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex,
            Object body,
            HttpHeaders headers,
            HttpStatusCode statusCode,
            WebRequest webRequest) {

        HttpServletRequest request =
                ((ServletWebRequest) webRequest).getRequest();

        ProblemDetail problem;

        if (ex instanceof MethodArgumentNotValidException validationEx) {

            problem = buildProblem(
                    ErrorCode.VALIDATION_FAILED,
                    "One or more request fields are invalid.",
                    request
            );

            List<Map<String, String>> fieldErrors =
                    validationEx.getBindingResult()
                            .getFieldErrors()
                            .stream()
                            .map(error -> Map.of(
                                    "field", error.getField(),
                                    "message", Objects.toString(
                                            error.getDefaultMessage(),
                                            "Invalid value"
                                    )
                            ))
                            .toList();

            problem.setProperty("errors", fieldErrors);

        } else if (ex instanceof MissingRequestHeaderException headerEx
                && "Idempotency-Key".equalsIgnoreCase(
                headerEx.getHeaderName())) {

            problem = buildProblem(
                    ErrorCode.MISSING_IDEMPOTENCY_KEY,
                    "The Idempotency-Key header is required.",
                    request
            );

        } else if (ex instanceof HttpMessageNotReadableException) {

            problem = buildProblem(
                    ErrorCode.INVALID_JSON,
                    "Request body is missing, malformed or contains "
                            + "an incompatible field type.",
                    request
            );

        } else if (ex instanceof TypeMismatchException) {

            problem = buildProblem(
                    ErrorCode.INVALID_PARAMETER,
                    "A request parameter has an invalid value.",
                    request
            );

        } else if (ex instanceof ResponseStatusException statusEx
                && statusEx.getStatusCode().value() == 400) {

            problem = buildProblem(
                    ErrorCode.INVALID_PARAMETER,
                    Objects.toString(
                            statusEx.getReason(),
                            "Invalid request"
                    ),
                    request
            );

        } else {

            problem = ProblemDetail.forStatusAndDetail(
                    statusCode,
                    statusCode.is5xxServerError()
                            ? "An internal server error occurred."
                            : "The request could not be processed."
            );

            problem.setInstance(
                    URI.create(request.getRequestURI())
            );

            problem.setProperty(
                    "errorCode",
                    "HTTP_" + statusCode.value()
            );

            problem.setProperty(
                    "timestamp",
                    Instant.now()
            );

            problem.setProperty(
                    "correlationId",
                    MDC.get(CorrelationIdFilter.MDC_KEY)
            );

            problem.setProperty("retryable", false);
        }

        HttpHeaders responseHeaders = new HttpHeaders();

        responseHeaders.putAll(headers);

        responseHeaders.setContentType(
                MediaType.APPLICATION_PROBLEM_JSON
        );

        return super.handleExceptionInternal(
                ex,
                problem,
                responseHeaders,
                HttpStatusCode.valueOf(problem.getStatus()),
                webRequest
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpectedException(
            Exception ex,
            HttpServletRequest request) {

        log.error(
                "Unexpected exception while processing {} {}",
                request.getMethod(),
                request.getRequestURI(),
                ex
        );

        return buildResponse(
                ErrorCode.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred. "
                        + "Please contact support with the correlation ID.",
                request
        );
    }
}