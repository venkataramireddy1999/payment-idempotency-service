package dev.nonsyncbobbal.payment_idempotency_service.util;



import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.internal.NormalizedPaymentRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;

public final class PaymentRequestNormalizer {

    private PaymentRequestNormalizer() {
    }

    public static NormalizedPaymentRequest normalize(
            PaymentRequest request) {

        BigDecimal normalizedAmount = request.amount()
                .setScale(2, RoundingMode.UNNECESSARY);

        String normalizedDescription =
                Normalizer.normalize(
                        request.description().strip(),
                        Normalizer.Form.NFC
                );

        return new NormalizedPaymentRequest(
                request.walletId(),
                normalizedAmount,
                normalizedDescription
        );
    }
}