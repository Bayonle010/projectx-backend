package com.project_x.messaging.event;

import java.util.UUID;

/** Published inside the transaction that stored a new message. */
public record MessageSentEvent(UUID messageId) {
}
