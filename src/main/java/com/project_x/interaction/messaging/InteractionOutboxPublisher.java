package com.project_x.interaction.messaging;

import com.project_x.core.messaging.ConfirmedRabbitPublisher;
import com.project_x.interaction.entity.InteractionOutboxEvent;
import com.project_x.interaction.enums.OutboxEventStatus;
import com.project_x.interaction.repository.InteractionOutboxEventRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class InteractionOutboxPublisher {

    private static final long MAX_RETRY_DELAY_MILLISECONDS = 300_000;
    private static final int MAX_ERROR_LENGTH = 1000;

    private final InteractionOutboxEventRepository outboxRepository;
    private final ConfirmedRabbitPublisher rabbitPublisher;
    private final int batchSize;

    public InteractionOutboxPublisher(
            InteractionOutboxEventRepository outboxRepository,
            ConfirmedRabbitPublisher rabbitPublisher,
            @Value("${app.interaction.outbox-batch-size:100}") int batchSize
    ) {
        this.outboxRepository = outboxRepository;
        this.rabbitPublisher = rabbitPublisher;
        this.batchSize = batchSize;
    }

    @Transactional
    public BatchResult publishPendingEvents() {
        Instant now = Instant.now();
        List<InteractionOutboxEvent> events =
                outboxRepository.lockNextPendingBatch(now, batchSize);

        for (InteractionOutboxEvent event : events) {
            if (!publish(event, now)) {
                // A broker outage normally affects the whole batch. Stop after
                // the first failed confirmation so one polling cycle cannot
                // hold a database transaction open for batchSize * timeout.
                Instant nextRetry = outboxRepository.findNextRetryAfter(now);
                if (nextRetry == null || event.getNextAttemptAt().isBefore(nextRetry)) {
                    nextRetry = event.getNextAttemptAt();
                }
                return new BatchResult(false, nextRetry);
            }
        }
        // A full batch may mean more due events remain. Each batch commits
        // separately before the worker starts the next one.
        if (events.size() == batchSize) {
            return new BatchResult(true, null);
        }
        // Recover future retries persisted before a restart, including those
        // which became due while this batch was being published.
        return new BatchResult(false, outboxRepository.findNextRetryAfter(now));
    }

    private boolean publish(
            InteractionOutboxEvent event,
            Instant attemptedAt
    ) {
        event.setPublishAttempts(event.getPublishAttempts() + 1);

        try {
            rabbitPublisher.publish(
                    InteractionRabbitTopology.EXCHANGE,
                    InteractionRabbitTopology.ROUTING_KEY,
                    event.getPayload(),
                    event.getId().toString(),
                    Map.of()
            );

            event.setStatus(OutboxEventStatus.PUBLISHED);
            event.setPublishedAt(attemptedAt);
            event.setNextAttemptAt(null);
            event.setLastError(null);
            return true;
        } catch (RuntimeException exception) {
            event.setNextAttemptAt(Instant.now().plusMillis(
                    retryDelayMilliseconds(event.getPublishAttempts())
            ));
            event.setLastError(truncate(exception.getMessage()));
            log.warn(
                    "Interaction outbox event could not be published: eventId={}, attempt={}, error={}",
                    event.getId(),
                    event.getPublishAttempts(),
                    exception.getMessage()
            );
            return false;
        }
    }

    private long retryDelayMilliseconds(int attempts) {
        int exponent = Math.min(Math.max(attempts - 1, 0), 9);
        long delay = 1_000L * (1L << exponent);
        return Math.min(delay, MAX_RETRY_DELAY_MILLISECONDS);
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_ERROR_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_ERROR_LENGTH);
    }

    public record BatchResult(boolean hasMore, Instant retryAt) {
    }
}
