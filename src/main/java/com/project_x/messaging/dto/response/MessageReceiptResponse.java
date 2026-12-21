package com.project_x.messaging.dto.response;

import com.project_x.messaging.enums.MessageStatus;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record MessageReceiptResponse(
        UUID conversationId,
        UUID upToMessageId,
        MessageStatus status,
        Instant at,
        int updatedCount,
        long unreadCount
) {
}
