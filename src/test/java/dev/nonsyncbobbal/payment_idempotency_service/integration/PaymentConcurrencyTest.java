package dev.nonsyncbobbal.payment_idempotency_service.integration;

import dev.nonsyncbobbal.payment_idempotency_service.dto.WalletRequest;
import dev.nonsyncbobbal.payment_idempotency_service.entity.Wallet;
import dev.nonsyncbobbal.payment_idempotency_service.repository.PaymentRepository;
import dev.nonsyncbobbal.payment_idempotency_service.repository.WalletRepository;
import dev.nonsyncbobbal.payment_idempotency_service.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import java.util.concurrent.*;

import java.util.function.IntFunction;
import java.util.function.IntUnaryOperator;

import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class PaymentConcurrencyTest {

    @LocalServerPort
    private int port;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long walletId;

    private static final HttpClient CLIENT =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .build();

    private record Result(
            int status,
            String location,
            int amount
    ) {
    }

    @BeforeEach
    void setUp() {

        walletId = paymentService.createWallet(
                new WalletRequest(
                        "Concurrency Test",
                        new BigDecimal("10000")
                )
        ).id();
    }

    // Add the remaining methods here

    private List<Result> executeRequests(
            int totalRequests,
            IntFunction<String> keyGenerator,
            IntUnaryOperator amountGenerator)
            throws Exception {

        int workers = Math.min(20, totalRequests);

        ExecutorService executor =
                Executors.newFixedThreadPool(workers);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        List<Future<Result>> futures =
                new ArrayList<>();

        try {

            for (int i = 0; i < totalRequests; i++) {

                int index = i;

                futures.add(executor.submit(() -> {

                    startLatch.await();

                    String key = keyGenerator.apply(index);

                    int amount = amountGenerator.applyAsInt(index);

                    String body = """
                        {
                            "walletId": %d,
                            "amount": %d,
                            "description": "Concurrency test"
                        }
                        """.formatted(walletId, amount);

                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(
                                    "http://127.0.0.1:"
                                            + port
                                            + "/api/payments"
                            ))
                            .timeout(Duration.ofSeconds(30))
                            .header(
                                    "Content-Type",
                                    "application/json"
                            )
                            .header("Idempotency-Key", key)
                            .POST(
                                    HttpRequest.BodyPublishers
                                            .ofString(body)
                            )
                            .build();

                    HttpResponse<String> response =
                            CLIENT.send(
                                    request,
                                    HttpResponse.BodyHandlers
                                            .ofString()
                            );

                    return new Result(
                            response.statusCode(),
                            response.headers()
                                    .firstValue("Location")
                                    .orElse(""),
                            amount
                    );
                }));
            }

            startLatch.countDown();

            List<Result> results = new ArrayList<>();

            long deadline = System.nanoTime()
                    + TimeUnit.SECONDS.toNanos(120);

            for (Future<Result> future : futures) {

                long remaining = deadline - System.nanoTime();

                if (remaining <= 0) {

                    throw new TimeoutException(
                            "Concurrent test exceeded time limit"
                    );
                }

                results.add(
                        future.get(
                                remaining,
                                TimeUnit.NANOSECONDS
                        )
                );
            }

            return results;

        } finally {

            executor.shutdownNow();

            executor.awaitTermination(
                    10,
                    TimeUnit.SECONDS
            );
        }
    }

    @Test
    void shouldDeductBalanceOnlyOnceFor100ConcurrentRequests()
            throws Exception {

        String key = UUID.randomUUID().toString();

        List<Result> results = executeRequests(
                100,
                i -> key,
                i -> 100
        );

        assertThat(results).hasSize(100);

        assertThat(results)
                .allMatch(result -> result.status() == 201);

        Set<String> paymentLocations = results.stream()
                .map(Result::location)
                .collect(Collectors.toSet());

        assertThat(paymentLocations)
                .hasSize(1)
                .doesNotContain("");

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("9900.00");

        assertThat(wallet.getVersion())
                .isEqualTo(1L);

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(1);

        Long recordCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_records
                WHERE wallet_id = ?
                  AND status = 'COMPLETED'
                """,
                Long.class,
                walletId
        );

        assertThat(recordCount).isEqualTo(1L);
    }

    @Test
    void shouldProcess100IndependentPayments()
            throws Exception {

        String prefix = UUID.randomUUID().toString();

        List<Result> results = executeRequests(
                100,
                i -> prefix + "-" + i,
                i -> 100
        );

        assertThat(results).hasSize(100);

        assertThat(results)
                .allMatch(result -> result.status() == 201);

        Set<String> paymentLocations = results.stream()
                .map(Result::location)
                .collect(Collectors.toSet());

        assertThat(paymentLocations)
                .hasSize(100)
                .doesNotContain("");

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("0.00");

        assertThat(wallet.getVersion())
                .isEqualTo(100L);

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(100);
    }

    @Test
    void shouldNeverAllowNegativeBalance()
            throws Exception {

        String prefix = UUID.randomUUID().toString();

        List<Result> results = executeRequests(
                20,
                i -> prefix + "-" + i,
                i -> 1000
        );

        long successful = results.stream()
                .filter(result -> result.status() == 201)
                .count();

        long insufficientBalance = results.stream()
                .filter(result -> result.status() == 422)
                .count();

        assertThat(successful).isEqualTo(10);

        assertThat(insufficientBalance).isEqualTo(10);

        Wallet wallet = walletRepository
                .findById(walletId)
                .orElseThrow();

        assertThat(wallet.getBalance())
                .isEqualByComparingTo("0.00");

        assertThat(wallet.getVersion())
                .isEqualTo(10L);

        assertThat(paymentRepository.findByWallet_Id(walletId))
                .hasSize(10);

        Long completedKeys = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM idempotency_records
                WHERE wallet_id = ?
                """,
                Long.class,
                walletId
        );

        assertThat(completedKeys).isEqualTo(10L);
    }
}