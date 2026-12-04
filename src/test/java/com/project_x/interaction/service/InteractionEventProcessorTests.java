package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.repository.UserPropertyInteractionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InteractionEventProcessorTests {

    private UserPropertyInteractionRepository interactionRepository;
    private UserPropertyAffinityUpdater affinityUpdater;
    private InteractionEventProcessor processor;

    @BeforeEach
    void setUp() {
        interactionRepository = mock(UserPropertyInteractionRepository.class);
        affinityUpdater = mock(UserPropertyAffinityUpdater.class);
        processor = new InteractionEventProcessor(
                interactionRepository,
                new ObjectMapper(),
                affinityUpdater
        );
    }

    @Test
    void updatesAffinityOnlyWhenInteractionWasInsertedForTheFirstTime() {
        InteractionEventMessage event = event();
        when(interactionRepository.insertIfAbsent(
                event.eventId(),
                event.userId(),
                event.listingId(),
                event.interactionType().name(),
                event.occurredAt(),
                null
        )).thenReturn(1);

        processor.process(event);

        verify(affinityUpdater).update(event);
    }

    @Test
    void duplicateDeliveryCannotIncreaseAffinityAgain() {
        InteractionEventMessage event = event();
        when(interactionRepository.insertIfAbsent(
                any(), any(), any(), any(), any(), isNull()
        )).thenReturn(0);

        processor.process(event);

        verify(affinityUpdater, never()).update(any());
    }

    private InteractionEventMessage event() {
        return new InteractionEventMessage(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                InteractionType.VIEW_DETAILS,
                Instant.now(),
                Map.of()
        );
    }
}
