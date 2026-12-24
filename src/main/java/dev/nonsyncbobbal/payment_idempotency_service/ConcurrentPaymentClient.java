package dev.nonsyncbobbal.payment_idempotency_service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.time.Duration;

import java.util.Map;
import java.util.UUID;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import java.util.concurrent.atomic.AtomicInteger;

public class ConcurrentPaymentClient {

    private static final int TOTAL_REQUESTS = 100;

    private static final int THREAD_POOL_SIZE = 20;

    private static final long WALLET_ID = 9L;

    private static final String BASE_URL =
            "http://localhost:8080";

    private static final String RUN_ID =
            UUID.randomUUID().toString();

    private static final TestScenario SCENARIO =
            TestScenario.SAME_KEY_SAME_AMOUNT;

    private enum TestScenario {

        SAME_KEY_SAME_AMOUNT,

        SAME_KEY_DIFFERENT_AMOUNT,

        DIFFERENT_KEYS_SAME_AMOUNT
    }

    public static void main(String[] args)
            throws InterruptedException {

        ExecutorService executor =
                Executors.newFixedThreadPool(THREAD_POOL_SIZE);

        CountDownLatch startLatch =
                new CountDownLatch(1);

        CountDownLatch completionLatch =
                new CountDownLatch(TOTAL_REQUESTS);

        Map<Integer, Integer> statusCounts =
                new ConcurrentHashMap<>();

        AtomicInteger failedRequests =
                new AtomicInteger();

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        try {

            for (int i = 1; i <= TOTAL_REQUESTS; i++) {

                int requestNumber = i;

                executor.submit(() -> {

                    try {

                        startLatch.await();

                        String key = generateKey(requestNumber);

                        int amount = generateAmount(requestNumber);

                        String requestBody = """
                                {
                                  "walletId": %d,
                                  "amount": %d,
                                  "description": "Phase 7 Test"
                                }
                                """.formatted(WALLET_ID, amount);

                        HttpRequest request =
                                HttpRequest.newBuilder()
                                        .uri(
                                            URI.create(
                                                BASE_URL
                                                + "/api/payments"
                                            )
                                        )
                                        .timeout(
                                            Duration.ofSeconds(30)
                                        )
                                        .header(
                                            "Content-Type",
                                            "application/json"
                                        )
                                        .header(
                                            "Idempotency-Key",
                                            key
                                        )
                                        .POST(
                                            HttpRequest.BodyPublishers
                                                .ofString(requestBody)
                                        )
                                        .build();

                        HttpResponse<String> response =
                                client.send(
                                    request,
                                    HttpResponse.BodyHandlers
                                            .ofString()
                                );

                        statusCounts.merge(
                                response.statusCode(),
                                1,
                                Integer::sum
                        );

                        System.out.println(
                                "Request: " + requestNumber
                                + " | Key: " + key
                                + " | Amount: " + amount
                                + " | Status: "
                                + response.statusCode()
                        );

                    } catch (InterruptedException e) {

                        Thread.currentThread().interrupt();

                        failedRequests.incrementAndGet();

                    } catch (Exception e) {

                        failedRequests.incrementAndGet();

                        System.out.println(
                                "Request failed: "
                                + e.getMessage()
                        );

                    } finally {

                        completionLatch.countDown();
                    }
                });
            }

            System.out.println("Scenario: " + SCENARIO);

            System.out.println("Run ID: " + RUN_ID);

            System.out.println(
                    "Total Requests: " + TOTAL_REQUESTS
            );

            long startTime = System.nanoTime();

            startLatch.countDown();

            boolean completed = completionLatch.await(
                    120,
                    TimeUnit.SECONDS
            );

            long duration = TimeUnit.NANOSECONDS.toMillis(
                    System.nanoTime() - startTime
            );

            System.out.println("\n-------- SUMMARY --------");

            System.out.println(
                    "Completed: " + completed
            );

            System.out.println(
                    "HTTP Status Counts: " + statusCounts
            );

            System.out.println(
                    "Transport Failures: "
                    + failedRequests.get()
            );

            System.out.println(
                    "Execution Time: " + duration + " ms"
            );

        } finally {

            executor.shutdownNow();
        }
    }

    private static String generateKey(int requestNumber) {

        return switch (SCENARIO) {

            case SAME_KEY_SAME_AMOUNT,
                 SAME_KEY_DIFFERENT_AMOUNT -> RUN_ID;

            case DIFFERENT_KEYS_SAME_AMOUNT ->
                    RUN_ID + "-" + requestNumber;
        };
    }

    private static int generateAmount(int requestNumber) {

        return switch (SCENARIO) {

            case SAME_KEY_SAME_AMOUNT,
                 DIFFERENT_KEYS_SAME_AMOUNT -> 100;

            case SAME_KEY_DIFFERENT_AMOUNT ->
                    requestNumber % 2 == 0 ? 100 : 200;
        };
    }
}