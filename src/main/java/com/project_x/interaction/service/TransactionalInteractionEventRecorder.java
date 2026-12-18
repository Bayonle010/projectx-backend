package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.entity.InteractionOutboxEvent;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.enums.OutboxEventStatus;
import com.project_x.interaction.messaging.InteractionOutboxReady;
import com.project_x.interaction.repository.InteractionOutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionalInteractionEventRecorder
        implements InteractionEventRecorder {

    private static final String AGGREGATE_TYPE = "USER_PROPERTY_INTERACTION";

    private final InteractionOutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * This method intentionally participates in the caller's transaction.
     * The business change and its event are therefore committed or rolled
     * back together, while all expensive processing remains asynchronous.
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID record(
            UUID userId,
            UUID listingId,
            InteractionType interactionType,
            Map<String, Object> metadata
    ) {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        InteractionEventMessage message = new InteractionEventMessage(
                eventId,
                userId,
                listingId,
                interactionType,
                occurredAt,
                metadata
        );

        outboxRepository.save(InteractionOutboxEvent.builder()
                .id(eventId)
                .aggregateType(AGGREGATE_TYPE)
                .aggregateId(userId)
                .eventType(interactionType.name())
                .payload(serialize(message))
                .status(OutboxEventStatus.PENDING)
                .nextAttemptAt(occurredAt)
                .build());

        eventPublisher.publishEvent(new InteractionOutboxReady(eventId));
        return eventId;
    }

    private String serialize(InteractionEventMessage message) {
        try {
            return objectMapper.writeValueAsString(message);
        } catch (JacksonException exception) {
            throw new IllegalStateException(
                    "Interaction event could not be serialized",
                    exception
            );
        }
    }
}
