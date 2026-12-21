package com.project_x.messaging.dto.event;

import com.project_x.messaging.enums.MessageStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Pushed to {@code /user/queue/receipts} for the sender when the other
 * participant marks messages delivered or read. Every message of the
 * receiver's in the conversation up to and including {@code upToMessageId}
 * now has at least this status (READ implies DELIVERED).
 */
public record ReceiptEvent(
        UUID conversationId,
        UUID upToMessageId,
        MessageStatus status,
        Instant at
) {
}
