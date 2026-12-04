package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.repository.UserPropertyInteractionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class InteractionEventProcessor {

    private final UserPropertyInteractionRepository interactionRepository;
    private final ObjectMapper objectMapper;
    private final UserPropertyAffinityUpdater affinityUpdater;

    @Transactional
    public void process(InteractionEventMessage event) {
        int inserted = interactionRepository.insertIfAbsent(
                event.eventId(),
                event.userId(),
                event.listingId(),
                event.interactionType().name(),
                event.occurredAt(),
                serializeMetadata(event)
        );

        if (inserted == 1) {
            affinityUpdater.update(event);
        }
    }

    private String serializeMetadata(InteractionEventMessage event) {
        if (event.metadata().isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(event.metadata());
        } catch (JacksonException exception) {
            throw new IllegalArgumentException(
                    "Interaction metadata could not be serialized",
                    exception
            );
        }
    }
}
