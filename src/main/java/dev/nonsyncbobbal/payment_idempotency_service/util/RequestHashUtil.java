package dev.nonsyncbobbal.payment_idempotency_service.util;



import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.internal.NormalizedPaymentRequest;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class RequestHashUtil {

    public static final int CURRENT_VERSION = 2;

    private RequestHashUtil() {
    }

    public static String generateHash(
            PaymentRequest request,
            int version) {

        return switch (version) {

            case 1 -> generateVersionOne(request);

            case 2 -> generateVersionTwo(request);

            default -> throw new IllegalStateException(
                    "Unsupported fingerprint version: " + version
            );
        };
    }

    private static String generateVersionOne(
            PaymentRequest request) {

        String amount = request.amount()
                .setScale(2, RoundingMode.UNNECESSARY)
                .toPlainString();

        String description =
                request.description().strip();

        String canonicalRequest =
                request.walletId()
                        + "|"
                        + amount
                        + "|"
                        + description;

        return calculateHash(canonicalRequest);
    }

    private static String generateVersionTwo(
            PaymentRequest request) {

        NormalizedPaymentRequest normalized =
                PaymentRequestNormalizer.normalize(request);

        String canonicalRequest =
                encodeField("wallet-payment-v2")
                        + encodeField(
                        normalized.walletId().toString()
                )
                        + encodeField(
                        normalized.amount().toPlainString()
                )
                        + encodeField(
                        normalized.description()
                );

        return calculateHash(canonicalRequest);
    }

    private static String encodeField(String value) {

        int length = value.getBytes(
                StandardCharsets.UTF_8
        ).length;

        return length + ":" + value;
    }

    private static String calculateHash(String input) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] result = digest.digest(
                    input.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(result);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 algorithm unavailable",
                    exception
            );
        }
    }
}