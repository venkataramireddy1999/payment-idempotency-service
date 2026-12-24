package dev.nonsyncbobbal.payment_idempotency_service.controller;

import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentResponse;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletResponse;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentRetryService;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    private final PaymentRetryService paymentRetryService;

    @PostMapping("/wallets")
    public ResponseEntity<WalletResponse> createWallet(
            @Valid @RequestBody WalletRequest request) {

        WalletResponse response =
                paymentService.createWallet(request);

        URI location = URI.create(
                "/api/wallets/" + response.id()
        );

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/wallets/{walletId}")
    public ResponseEntity<WalletResponse> getWalletById(
            @PathVariable("walletId") Long walletId) {

        WalletResponse response =
                paymentService.getWalletById(walletId);

        return ResponseEntity.ok(response);
    }
    @PostMapping("/payments")
    public ResponseEntity<PaymentResponse> processPayment(

            @RequestHeader("Idempotency-Key")
            String idempotencyKey,

            @Valid
            @RequestBody PaymentRequest request) {

        PaymentResponse response =
                paymentRetryService.processPaymentWithRetry(
                        request,
                        idempotencyKey
                );

        URI location = URI.create(
                "/api/payments/" + response.paymentId()
        );

        return ResponseEntity
                .created(location)
                .body(response);
    }

    @GetMapping("/payments/{paymentId}")
    public ResponseEntity<PaymentResponse> getPaymentById(
            @PathVariable("paymentId") Long paymentId) {

        PaymentResponse response =
                paymentService.getPaymentById(paymentId);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/wallets/{walletId}/payments")
    public ResponseEntity<List<PaymentResponse>> getPaymentHistory(
            @PathVariable("walletId") Long walletId) {

        List<PaymentResponse> payments =
                paymentService.getPaymentHistory(walletId);

        return ResponseEntity.ok(payments);
    }
}
