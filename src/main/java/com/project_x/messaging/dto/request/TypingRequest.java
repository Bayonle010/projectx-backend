package com.project_x.messaging.dto.request;

import java.util.UUID;

/**
 * Sent by a client to {@code /app/typing}: {@code typing=true} while the user
 * types (repeat every few seconds), {@code false} when they stop or send.
 */
public record TypingRequest(
        UUID conversationId,
        Boolean typing
) {
}
