package com.project_x.interaction.messaging;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Wakes the outbox worker after a successful commit. A periodic recovery scan
 * also covers restarts, broker failures and missed in-memory wake-up signals.
 */
@Slf4j
@Component
public class InteractionOutboxDispatcher {

    private final InteractionOutboxPublisher publisher;
    // One worker and one queued wake-up are sufficient: each run drains due
    // database rows. Extra signals can be coalesced because rows are durable.
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1),
            runnable -> new Thread(runnable, "interaction-outbox"),
            new ThreadPoolExecutor.DiscardPolicy()
    );
    private final ScheduledThreadPoolExecutor retryScheduler = new ScheduledThreadPoolExecutor(
            1, runnable -> new Thread(runnable, "interaction-outbox-retry"));
    private ScheduledFuture<?> scheduledRetry;
    private Instant scheduledRetryAt;

    public InteractionOutboxDispatcher(InteractionOutboxPublisher publisher) {
        this.publisher = publisher;
        retryScheduler.setRemoveOnCancelPolicy(true);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOutboxReady(InteractionOutboxReady event) {
        wakeWorker();
    }

    @Scheduled(
            fixedDelayString = "${app.interaction.outbox-recovery-delay-ms:900000}",
            initialDelayString = "${app.interaction.outbox-initial-delay-ms:5000}"
    )
    public void recoverPendingEvents() {
        wakeWorker();
    }

    private void wakeWorker() {
        // Submission never waits for RabbitMQ or database I/O on the caller.
        executor.execute(this::drainPendingEvents);
    }

    void drainPendingEvents() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                InteractionOutboxPublisher.BatchResult result = publisher.publishPendingEvents();
                // The transactional publisher has committed before returning.
                scheduleRetry(result.retryAt());
                if (!result.hasMore()) {
                    return;
                }
            }
        } catch (RuntimeException exception) {
            log.warn("Outbox drain failed; pending events will be recovered", exception);
        }
    }

    private synchronized void scheduleRetry(Instant retryAt) {
        if (retryAt == null || retryScheduler.isShutdown()) {
            return;
        }
        // Keep only the earliest outstanding wake-up; subsequent scans will
        // discover the next persisted retry deadline.
        if (scheduledRetryAt != null && !retryAt.isBefore(scheduledRetryAt)) {
            return;
        }
        if (scheduledRetry != null) {
            scheduledRetry.cancel(false);
        }
        scheduledRetryAt = retryAt;
        long delay = Math.max(1, Duration.between(Instant.now(), retryAt).toNanos());
        scheduledRetry = retryScheduler.schedule(() -> retryDue(retryAt), delay, TimeUnit.NANOSECONDS);
    }

    private synchronized void retryDue(Instant retryAt) {
        if (!retryAt.equals(scheduledRetryAt)) {
            return;
        }
        scheduledRetryAt = null;
        scheduledRetry = null;
        wakeWorker();
    }

    @PreDestroy
    public synchronized void shutdown() {
        retryScheduler.shutdownNow();
        executor.shutdownNow();
    }
}
