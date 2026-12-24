package dev.nonsyncbobbal.payment_idempotency_service.unit;

import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.util.RequestHashUtil;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

class RequestHashUtilTest {

    @Test
    void sameRequestShouldProduceSameFingerprint() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        String first =
                RequestHashUtil.generateHash(request, 2);

        String second =
                RequestHashUtil.generateHash(request, 2);

        assertThat(first).isEqualTo(second);
    }

    @Test
    void equivalentAmountsShouldProduceSameFingerprint() {

        PaymentRequest first = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        PaymentRequest second = new PaymentRequest(
                1L,
                new BigDecimal("1000.00"),
                "Electricity bill"
        );

        assertThat(RequestHashUtil.generateHash(first, 2))
                .isEqualTo(
                        RequestHashUtil.generateHash(second, 2)
                );
    }

    @Test
    void changedAmountShouldProduceDifferentFingerprint() {

        PaymentRequest first = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        PaymentRequest second = new PaymentRequest(
                1L,
                new BigDecimal("2000"),
                "Electricity bill"
        );

        assertThat(RequestHashUtil.generateHash(first, 2))
                .isNotEqualTo(
                        RequestHashUtil.generateHash(second, 2)
                );
    }

    @Test
    void shouldSupportBothFingerprintVersions() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        String versionOne =
                RequestHashUtil.generateHash(request, 1);

        String versionTwo =
                RequestHashUtil.generateHash(request, 2);

        assertThat(versionOne).hasSize(64);

        assertThat(versionTwo).hasSize(64);

        assertThat(versionOne).isNotEqualTo(versionTwo);
    }

    @Test
    void shouldRejectUnsupportedVersion() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        assertThatThrownBy(
                () -> RequestHashUtil.generateHash(request, 99)
        ).isInstanceOf(IllegalStateException.class);
    }
}