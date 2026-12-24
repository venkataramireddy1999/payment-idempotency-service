package dev.nonsyncbobbal.payment_idempotency_service.integration;

import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.filter.CorrelationIdFilter;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.http.MediaType;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.*;

import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.*;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
class PaymentControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CorrelationIdFilter correlationIdFilter;

    @Autowired
    private PaymentService paymentService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(correlationIdFilter)
                .build();
    }

    // Add the following tests

    @Test
    void shouldCreateWalletSuccessfully() throws Exception {

        String body = """
            {
                "customerName": "Rami",
                "initialBalance": 10000
            }
            """;

        mockMvc.perform(
                        post("/api/wallets")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.customerName")
                        .value("Rami"))
                .andExpect(jsonPath("$.balance")
                        .value(10000.0));
    }

    @Test
    void shouldRejectMissingIdempotencyKey() throws Exception {

        String body = """
            {
                "walletId": 1,
                "amount": 1000,
                "description": "Electricity bill"
            }
            """;

        mockMvc.perform(
                        post("/api/payments")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON
                ))
                .andExpect(jsonPath("$.errorCode")
                        .value("IDEMPOTENCY_002"))
                .andExpect(jsonPath("$.retryable")
                        .value(false));
    }

    @Test
    void shouldReturnFieldValidationErrors() throws Exception {

        String body = """
            {
                "walletId": null,
                "amount": -100,
                "description": ""
            }
            """;

        mockMvc.perform(
                        post("/api/payments")
                                .header("Idempotency-Key", "TEST-001")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode")
                        .value("VALIDATION_001"))
                .andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.errors.length()")
                        .value(3));
    }

    @Test
    void shouldReturnSameCorrelationId() throws Exception {

        mockMvc.perform(
                        get("/api/wallets/999999999")
                                .header(
                                        "X-Correlation-ID",
                                        "CORR-TEST-101"
                                )
                )
                .andExpect(status().isNotFound())
                .andExpect(header().string(
                        "X-Correlation-ID",
                        "CORR-TEST-101"
                ))
                .andExpect(jsonPath("$.correlationId")
                        .value("CORR-TEST-101"))
                .andExpect(jsonPath("$.errorCode")
                        .value("WALLET_001"));
    }

    @Test
    void shouldRejectMalformedJson() throws Exception {

        String body = """
            {
                "walletId": 1,
                "amount":
            }
            """;

        mockMvc.perform(
                        post("/api/payments")
                                .header("Idempotency-Key", "TEST-002")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode")
                        .value("VALIDATION_002"));
    }

    @Test
    void shouldReplayOriginalPaymentThroughHttp()
            throws Exception {

        Long walletId = paymentService.createWallet(
                new WalletRequest(
                        "HTTP Test",
                        new BigDecimal("10000")
                )
        ).id();

        String key = UUID.randomUUID().toString();

        String body = """
            {
                "walletId": %d,
                "amount": 1000,
                "description": "Electricity bill"
            }
            """.formatted(walletId);

        String firstLocation = mockMvc.perform(
                        post("/api/payments")
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        assertThat(firstLocation).isNotBlank();

        mockMvc.perform(
                        post("/api/payments")
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body)
                )
                .andExpect(status().isCreated())
                .andExpect(header().string(
                        "Location",
                        firstLocation
                ));

        assertThat(
                paymentService.getWalletById(walletId).balance()
        ).isEqualByComparingTo("9000");

        assertThat(
                paymentService.getPaymentHistory(walletId)
        ).hasSize(1);
    }
}