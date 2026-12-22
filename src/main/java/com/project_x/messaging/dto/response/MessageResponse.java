package com.project_x.messaging.dto.response;

import com.project_x.messaging.enums.MessageStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder(toBuilder = true)
public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID clientMessageId,
        UUID senderId,
        boolean mine,
        /** Null for a files-only message. */
        String body,
        /** Files in the order the sender picked; empty for a text-only message. */
        List<MessageAttachmentResponse> attachments,
        MessageStatus status,
        Instant createdAt,
        Instant deliveredAt,
        Instant readAt
) {
}
