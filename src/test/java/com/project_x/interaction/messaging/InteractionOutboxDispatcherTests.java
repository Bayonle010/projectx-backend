package com.project_x.interaction.messaging;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InteractionOutboxDispatcherTests {

    @Test
    void committedEventWakesWorkerWithoutPublishingOnCallerThread() throws InterruptedException {
        InteractionOutboxPublisher publisher = mock(InteractionOutboxPublisher.class);
        AtomicReference<Thread> worker = new AtomicReference<>();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        when(publisher.publishPendingEvents()).thenAnswer(invocation -> {
            worker.set(Thread.currentThread());
            started.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } finally {
                finished.countDown();
            }
            return new InteractionOutboxPublisher.BatchResult(false, null);
        });
        InteractionOutboxDispatcher dispatcher = new InteractionOutboxDispatcher(publisher);
        try {
            dispatcher.onOutboxReady(new InteractionOutboxReady(UUID.randomUUID()));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(worker.get()).isNotSameAs(Thread.currentThread());
            release.countDown();
            assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            release.countDown();
            dispatcher.shutdown();
        }
    }

    @Test
    void recoveryDrainsMultipleBatchesUntilNoMoreWork() {
        InteractionOutboxPublisher publisher = mock(InteractionOutboxPublisher.class);
        when(publisher.publishPendingEvents()).thenReturn(
                new InteractionOutboxPublisher.BatchResult(true, null),
                new InteractionOutboxPublisher.BatchResult(true, null),
                new InteractionOutboxPublisher.BatchResult(false, null)
        );
        InteractionOutboxDispatcher dispatcher = new InteractionOutboxDispatcher(publisher);
        try {
            dispatcher.drainPendingEvents();
            verify(publisher, times(3)).publishPendingEvents();
        } finally {
            dispatcher.shutdown();
        }
    }

    @Test
    void retriesAutomaticallyWithoutAnotherInteractionOrRecoveryScan() throws InterruptedException {
        InteractionOutboxPublisher publisher = mock(InteractionOutboxPublisher.class);
        CountDownLatch retried = new CountDownLatch(1);
        AtomicReference<Instant> retryDeadline = new AtomicReference<>();
        AtomicReference<Instant> retryStarted = new AtomicReference<>();
        when(publisher.publishPendingEvents()).thenAnswer(invocation -> {
            Instant deadline = Instant.now().plusMillis(100);
            retryDeadline.set(deadline);
            return new InteractionOutboxPublisher.BatchResult(false, deadline);
        }).thenAnswer(invocation -> {
            retryStarted.set(Instant.now());
            retried.countDown();
            return new InteractionOutboxPublisher.BatchResult(false, null);
        });
        InteractionOutboxDispatcher dispatcher = new InteractionOutboxDispatcher(publisher);
        try {
            dispatcher.onOutboxReady(new InteractionOutboxReady(UUID.randomUUID()));
            assertThat(retried.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(retryStarted.get()).isAfterOrEqualTo(retryDeadline.get().minusMillis(1));
            verify(publisher, times(2)).publishPendingEvents();
        } finally {
            dispatcher.shutdown();
        }
    }
}
