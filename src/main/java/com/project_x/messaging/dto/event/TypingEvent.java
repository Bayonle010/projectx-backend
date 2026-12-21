package com.project_x.messaging.dto.event;

import java.util.UUID;

/**
 * Pushed to {@code /user/queue/typing} for the other participant. Show the
 * typing dots while {@code typing} is true; hide them on false, on a new
 * message from this user, or after a few seconds without another event.
 */
public record TypingEvent(
        UUID conversationId,
        UUID userId,
        boolean typing
) {
}
