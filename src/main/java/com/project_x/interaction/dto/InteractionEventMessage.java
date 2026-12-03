package com.project_x.interaction.dto;

import com.project_x.interaction.enums.InteractionType;

import java.time.Instant;
import java.util.UUID;

public record InteractionEventMessage(
        UUID eventId,
        UUID userId,
        UUID listingId,
        InteractionType interactionType,
        Instant occurredAt
) {
}
