package dev.nonsyncbobbal.payment_idempotency_service.scheduler;



import dev.nonsyncbobbal.payment_idempotency_service.repository.IdempotencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition
        .ConditionalOnProperty;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(
        name = "app.idempotency.cleanup-enabled",
        havingValue = "true"
)
public class IdempotencyCleanupScheduler {

    private final IdempotencyRepository idempotencyRepository;

    @Value("${app.idempotency.cleanup-batch-size:500}")
    private int batchSize;

    @Scheduled(
        cron = "${app.idempotency.cleanup-cron:0 0 * * * *}",
        zone = "UTC"
    )
    @Transactional
    public void cleanupExpiredRecords() {

        if (batchSize <= 0) {

            throw new IllegalStateException(
                    "Cleanup batch size must be positive"
            );
        }

        int deletedRecords =
                idempotencyRepository.deleteExpiredRecords(
                        batchSize
                );

        log.info(
                "Expired idempotency records selected for deletion: {}",
                deletedRecords
        );
    }
}