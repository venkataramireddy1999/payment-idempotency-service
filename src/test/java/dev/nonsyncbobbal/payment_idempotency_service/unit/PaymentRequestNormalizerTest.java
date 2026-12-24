package dev.nonsyncbobbal.payment_idempotency_service.unit;



import dev.nonsyncbobbal.payment_idempotency_service.dto.PaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.dto.internal.NormalizedPaymentRequest;
import dev.nonsyncbobbal.payment_idempotency_service.util.PaymentRequestNormalizer;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.*;

class PaymentRequestNormalizerTest {

    @Test
    void shouldNormalizePaymentAmount() {

        // Arrange
        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity bill"
        );

        // Act
        NormalizedPaymentRequest result =
                PaymentRequestNormalizer.normalize(request);

        // Assert
        assertThat(result.amount())
                .isEqualTo(new BigDecimal("1000.00"));

        assertThat(result.amount().scale())
                .isEqualTo(2);
    }

    @Test
    void shouldRemoveSurroundingWhitespace() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "   Electricity bill   "
        );

        NormalizedPaymentRequest result =
                PaymentRequestNormalizer.normalize(request);

        assertThat(result.description())
                .isEqualTo("Electricity bill");
    }

    @Test
    void shouldPreserveInternalWhitespace() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000"),
                "Electricity    bill"
        );

        NormalizedPaymentRequest result =
                PaymentRequestNormalizer.normalize(request);

        assertThat(result.description())
                .isEqualTo("Electricity    bill");
    }

    @Test
    void shouldNormalizeUnicodeCharacters() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("100"),
                "Cafe\u0301"
        );

        NormalizedPaymentRequest result =
                PaymentRequestNormalizer.normalize(request);

        assertThat(result.description())
                .isEqualTo("Caf\u00e9");
    }

    @Test
    void shouldRejectAmountRequiringRounding() {

        PaymentRequest request = new PaymentRequest(
                1L,
                new BigDecimal("1000.999"),
                "Electricity bill"
        );

        assertThatThrownBy(
                () -> PaymentRequestNormalizer.normalize(request)
        ).isInstanceOf(ArithmeticException.class);
    }
}