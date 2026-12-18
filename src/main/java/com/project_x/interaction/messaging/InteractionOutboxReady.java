package com.project_x.interaction.messaging;

import java.util.UUID;

/** Signals that an outbox row is available once its transaction commits. */
public record InteractionOutboxReady(UUID eventId) {
}
