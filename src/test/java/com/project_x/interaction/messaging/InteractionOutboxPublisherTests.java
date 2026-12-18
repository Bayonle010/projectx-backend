package com.project_x.interaction.messaging;

import com.project_x.core.messaging.ConfirmedRabbitPublisher;
import com.project_x.interaction.entity.InteractionOutboxEvent;
import com.project_x.interaction.enums.OutboxEventStatus;
import com.project_x.interaction.repository.InteractionOutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InteractionOutboxPublisherTests {

    private InteractionOutboxEventRepository repository;
    private ConfirmedRabbitPublisher rabbitPublisher;
    private InteractionOutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        repository = mock(InteractionOutboxEventRepository.class);
        rabbitPublisher = mock(ConfirmedRabbitPublisher.class);
        publisher = new InteractionOutboxPublisher(repository, rabbitPublisher, 100);
    }

    @Test
    void marksEventPublishedOnlyAfterRabbitConfirmation() {
        InteractionOutboxEvent event = pendingEvent();
        when(repository.lockNextPendingBatch(any(Instant.class), anyInt()))
                .thenReturn(List.of(event));

        publisher.publishPendingEvents();

        verify(rabbitPublisher).publish(
                eq(InteractionRabbitTopology.EXCHANGE),
                eq(InteractionRabbitTopology.ROUTING_KEY),
                eq(event.getPayload()),
                eq(event.getId().toString()),
                eq(Map.of())
        );
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        assertThat(event.getPublishAttempts()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isNull();
    }

    @Test
    void keepsEventPendingAndSchedulesRetryWhenPublishingFails() {
        InteractionOutboxEvent event = pendingEvent();
        when(repository.lockNextPendingBatch(any(Instant.class), anyInt()))
                .thenReturn(List.of(event));
        doThrow(new IllegalStateException("Rabbit unavailable"))
                .when(rabbitPublisher)
                .publish(
                        any(String.class),
                        any(String.class),
                        any(String.class),
                        any(String.class),
                        any(Map.class)
                );

        publisher.publishPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(event.getPublishedAt()).isNull();
        assertThat(event.getPublishAttempts()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isNotNull();
        assertThat(event.getLastError()).contains("Rabbit unavailable");

        // A later recovery scan can publish the same durable event ID.
        doNothing().when(rabbitPublisher).publish(
                any(String.class), any(String.class), any(String.class),
                any(String.class), any(Map.class)
        );
        publisher.publishPendingEvents();
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PUBLISHED);
        assertThat(event.getPublishAttempts()).isEqualTo(2);
        assertThat(event.getLastError()).isNull();
    }

    private InteractionOutboxEvent pendingEvent() {
        return InteractionOutboxEvent.builder()
                .id(UUID.randomUUID())
                .aggregateType("USER_PROPERTY_INTERACTION")
                .aggregateId(UUID.randomUUID())
                .eventType("BOOKMARKED")
                .payload("{\"eventId\":\"test\"}")
                .status(OutboxEventStatus.PENDING)
                .build();
    }
}
