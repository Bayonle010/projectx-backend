package com.project_x.interaction.repository;

import com.project_x.interaction.entity.InteractionOutboxEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface InteractionOutboxEventRepository
        extends JpaRepository<InteractionOutboxEvent, UUID> {

    @Query(value = """
            SELECT *
            FROM interaction_outbox_events
            WHERE status = 'PENDING'
              AND (next_attempt_at IS NULL OR next_attempt_at <= :now)
            ORDER BY created_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<InteractionOutboxEvent> lockNextPendingBatch(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Query("""
            SELECT MIN(event.nextAttemptAt)
            FROM InteractionOutboxEvent event
            WHERE event.status = com.project_x.interaction.enums.OutboxEventStatus.PENDING
              AND event.nextAttemptAt > :after
            """)
    Instant findNextRetryAfter(@Param("after") Instant after);
}
