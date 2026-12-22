package dev.nonsyncbobbal.payment_idempotency_service.util;


import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class RequestHashUtil {

    private RequestHashUtil() {
    }

    public static String generateHash(PaymentRequest request) {

        String normalizedAmount = request.amount()
                .setScale(2, RoundingMode.UNNECESSARY)
                .toPlainString();

        String normalizedDescription =
                request.description().strip();

        String normalizedRequest =
                request.walletId()
                + "|"
                + normalizedAmount
                + "|"
                + normalizedDescription;

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hashBytes = digest.digest(
                    normalizedRequest.getBytes(
                            StandardCharsets.UTF_8
                    )
            );

            return HexFormat.of().formatHex(hashBytes);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable",
                    exception
            );
        }
    }
}