package com.project_x.interaction.service;

import com.project_x.interaction.enums.InteractionType;
import java.util.Map;
import java.util.UUID;

public interface InteractionEventRecorder {

    default UUID record(UUID userId, UUID listingId,
            InteractionType interactionType
    ) {
        return record(userId, listingId, interactionType, Map.of());
    }

    UUID record(UUID userId, UUID listingId, InteractionType interactionType, Map<String, Object> metadata);
}
