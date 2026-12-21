package com.project_x.messaging.dto.response;

import com.project_x.messaging.enums.MessageStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder(toBuilder = true)
public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID clientMessageId,
        UUID senderId,
        boolean mine,
        String body,
        MessageStatus status,
        Instant createdAt,
        Instant deliveredAt,
        Instant readAt
) {
}
