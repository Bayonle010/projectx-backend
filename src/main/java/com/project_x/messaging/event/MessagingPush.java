package com.project_x.messaging.event;

import java.util.UUID;

/** One payload for every open session of one user. */
public record MessagingPush(
        UUID userId,
        String destination,
        Object payload
) {
}
