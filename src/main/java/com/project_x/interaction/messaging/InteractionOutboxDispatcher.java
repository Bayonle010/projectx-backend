package com.project_x.interaction.messaging;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.concurrent.ArrayBlockingQueue;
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

    public InteractionOutboxDispatcher(InteractionOutboxPublisher publisher) {
        this.publisher = publisher;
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
            while (!Thread.currentThread().isInterrupted()
                    && publisher.publishPendingEvents()) {
                // The publisher commits each batch in its own transaction.
            }
        } catch (RuntimeException exception) {
            log.warn("Outbox drain failed; pending events will be recovered", exception);
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
