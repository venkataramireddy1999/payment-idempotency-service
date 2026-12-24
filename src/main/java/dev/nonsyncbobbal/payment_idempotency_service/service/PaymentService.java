package dev.nonsyncbobbal.payment_idempotency_service.service;

import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletResponse;
import dev.nonsyncbobbal.payment_idempotency_service.dto.internal.NormalizedPaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.entity.IdempotencyRecord;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Payment;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;
import dev.nonsyncbobbal.payment_idempotency_service.enums.IdempotencyStatus;
import dev.nonsyncbobbal.payment_idempotency_service.enums.PaymentStatus;
import dev.nonsyncbobbal.payment_idempotency_service.exception.IdempotencyConflictException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.InsufficientBalanceException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.PaymentNotFoundException;
import dev.nonsyncbobbal.payment_idempotency_service.exception.WalletNotFoundException;
import dev.nonsyncbobbal.payment_idempotency_service.repository.IdempotencyRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.PaymentRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.WalletRepository;
import dev.nonsyncbobbal.payment_idempotency_service.util.PaymentRequestNormalizer;
import dev.nonsyncbobbal.payment_idempotency_service.util.RequestHashUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final WalletRepository walletRepository;

    private final PaymentRepository paymentRepository;

    private final IdempotencyRepository idempotencyRepository;

    @Value("${app.idempotency.retention-hours:168}")
    private long retentionHours;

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

    @Transactional
    public PaymentResponse processPayment(
            PaymentRequest request,
            String idempotencyKey) {

        validateIdempotencyKey(idempotencyKey);

        if (request.amount().compareTo(BigDecimal.ZERO) <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Payment amount must be positive"
            );
        }

        if (retentionHours <= 0) {

            throw new IllegalStateException(
                    "Retention period must be positive"
            );
        }

        if (!walletRepository.existsById(request.walletId())) {

            throw new WalletNotFoundException(
                    request.walletId()
            );
        }

        int currentVersion = RequestHashUtil.CURRENT_VERSION;

        String requestHash =
                RequestHashUtil.generateHash(
                        request,
                        currentVersion
                );

        int insertedRows =
                idempotencyRepository.claimIdempotencyKey(
                        request.walletId(),
                        idempotencyKey,
                        requestHash,
                        currentVersion,
                        retentionHours
                );

        IdempotencyRecord record =
                idempotencyRepository
                        .findByWallet_IdAndIdempotencyKey(
                                request.walletId(),
                                idempotencyKey
                        )
                        .orElseThrow(
                                () -> new IllegalStateException(
                                        "Idempotency record not found"
                                )
                        );

        if (insertedRows == 0) {

            return handleDuplicateRequest(
                    record,
                    request
            );
        }

        NormalizedPaymentRequest normalizedRequest =
                PaymentRequestNormalizer.normalize(request);

        return processNewPayment(
                normalizedRequest,
                record
        );
    }
    @Transactional(readOnly = true)
    public PaymentResponse getPaymentById(Long paymentId) {

        Payment payment = paymentRepository
                .findById(paymentId)
                .orElseThrow(
                        () -> new PaymentNotFoundException(paymentId)
                );

        return mapToPaymentResponse(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentHistory(Long walletId) {

        if (!walletRepository.existsById(walletId)) {

            throw new WalletNotFoundException(walletId);
        }

        List<Payment> payments =
                paymentRepository.findByWallet_Id(walletId);

        return payments.stream()
                .map(this::mapToPaymentResponse)
                .toList();
    }

    private PaymentResponse mapToPaymentResponse(Payment payment) {

        return new PaymentResponse(
                payment.getId(),
                payment.getWallet().getId(),
                payment.getAmount(),
                payment.getDescription(),
                payment.getStatus(),
                payment.getCreatedAt()
        );
    }

    private void validateIdempotencyKey(String idempotencyKey) {

        if (idempotencyKey == null ||
                idempotencyKey.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency key is required"
            );
        }

        if (idempotencyKey.length() > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency key cannot exceed 100 characters"
            );
        }
    }

    private PaymentResponse processNewPayment(
            NormalizedPaymentRequest request,
            IdempotencyRecord record) {

        Wallet wallet = walletRepository
                .findById(request.walletId())
                .orElseThrow(
                        () -> new WalletNotFoundException(
                                request.walletId()
                        )
                );

        BigDecimal amount = request.amount();

        if (wallet.getBalance().compareTo(amount) < 0) {

            throw new InsufficientBalanceException(
                    request.walletId()
            );
        }

        BigDecimal remainingBalance =
                wallet.getBalance().subtract(amount);

        wallet.setBalance(remainingBalance);

        Payment payment = Payment.builder()
                .wallet(wallet)
                .amount(amount)
                .description(request.description())
                .status(PaymentStatus.SUCCESS)
                .build();

        Payment savedPayment =
                paymentRepository.save(payment);

        record.setPayment(savedPayment);

        record.setStatus(IdempotencyStatus.COMPLETED);

        return mapToPaymentResponse(savedPayment);
    }

    private PaymentResponse handleDuplicateRequest(
            IdempotencyRecord record,
            PaymentRequest request) {

        int originalVersion = record.getHashVersion();

        String incomingHash =
                RequestHashUtil.generateHash(
                        request,
                        originalVersion
                );

        if (!record.getRequestHash().equals(incomingHash)) {

            throw new IdempotencyConflictException(
                    "Idempotency key already used with different request data"
            );
        }

        if (record.getStatus() != IdempotencyStatus.COMPLETED) {

            throw new IdempotencyConflictException(
                    "Payment request has not completed successfully"
            );
        }

        Payment existingPayment = record.getPayment();

        if (existingPayment == null) {

            throw new IllegalStateException(
                    "Completed idempotency record has no payment"
            );
        }

        return mapToPaymentResponse(existingPayment);
    }
}