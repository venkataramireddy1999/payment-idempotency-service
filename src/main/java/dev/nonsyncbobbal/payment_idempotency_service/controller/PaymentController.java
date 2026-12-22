package dev.nonsyncbobbal.payment_idempotency_service.controller;

import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletResponse;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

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
}
