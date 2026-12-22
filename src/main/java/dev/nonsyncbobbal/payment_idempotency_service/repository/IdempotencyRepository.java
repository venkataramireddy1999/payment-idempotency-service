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
                status,
                created_at,
                updated_at
            )
            VALUES (
                :walletId,
                :idempotencyKey,
                :requestHash,
                'PROCESSING',
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (wallet_id, idempotency_key)
            DO NOTHING
            """,
        nativeQuery = true
    )
    int claimIdempotencyKey(
            @Param("walletId") Long walletId,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("requestHash") String requestHash
    );
}