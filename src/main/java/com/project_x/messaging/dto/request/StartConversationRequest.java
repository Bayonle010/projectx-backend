package com.project_x.messaging.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record StartConversationRequest(
        @NotNull(message = "listingId is required")
        UUID listingId
) {
}
