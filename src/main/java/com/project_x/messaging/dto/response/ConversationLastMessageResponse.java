package com.project_x.messaging.dto.response;

import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record ConversationLastMessageResponse(
        UUID id,
        UUID senderId,
        boolean mine,
        String preview,
        Instant sentAt
) {
}
