package dev.nonsyncbobbal.payment_idempotency_service.repository;

import dev.nonsyncbobbal.payment_idempotency_service.entity.IdempotencyRecord;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface IdempotencyRepository
        extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord>
    findByWallet_IdAndIdempotencyKey(
            Long walletId,
            String idempotencyKey
    );

    @Modifying
    @Query(
            value = """
        INSERT INTO idempotency_records (
            wallet_id,
            idempotency_key,
            request_hash,
            hash_version,
            status,
            created_at,
            updated_at,
            expires_at
        )
        VALUES (
            :walletId,
            :idempotencyKey,
            :requestHash,
            :hashVersion,
            'PROCESSING',
            CURRENT_TIMESTAMP,
            CURRENT_TIMESTAMP,
            CURRENT_TIMESTAMP
                + (:retentionHours * INTERVAL '1 hour')
        )
        ON CONFLICT (wallet_id, idempotency_key)
        DO NOTHING
        """,
            nativeQuery = true
    )
    int claimIdempotencyKey(

            @Param("walletId")
            Long walletId,

            @Param("idempotencyKey")
            String idempotencyKey,

            @Param("requestHash")
            String requestHash,

            @Param("hashVersion")
            int hashVersion,

            @Param("retentionHours")
            long retentionHours
    );


    @Modifying
    @Query(
            value = """
        DELETE FROM idempotency_records
        WHERE id IN (
            SELECT id
            FROM idempotency_records
            WHERE expires_at IS NOT NULL
              AND expires_at < CURRENT_TIMESTAMP
              AND status = 'COMPLETED'
            ORDER BY expires_at
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
        )
        """,
            nativeQuery = true
    )
    int deleteExpiredRecords(
            @Param("batchSize") int batchSize
    );
}