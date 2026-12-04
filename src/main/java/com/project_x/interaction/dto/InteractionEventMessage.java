package com.project_x.interaction.dto;

import com.project_x.interaction.enums.InteractionType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record InteractionEventMessage(
        UUID eventId,
        UUID userId,
        UUID listingId,
        InteractionType interactionType,
        Instant occurredAt,
        Map<String, Object> metadata
) {
    public InteractionEventMessage {
        metadata = metadata == null ? Map.of() : metadata;
    }
}
