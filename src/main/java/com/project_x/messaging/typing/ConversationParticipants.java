package com.project_x.messaging.typing;

import java.util.UUID;

/** The two people in a conversation. */
public record ConversationParticipants(UUID seekerId, UUID ownerId) {

    public boolean includes(UUID userId) {
        return seekerId.equals(userId) || ownerId.equals(userId);
    }

    /** The participant who is not {@code userId}. Call only for a participant. */
    public UUID otherThan(UUID userId) {
        return seekerId.equals(userId) ? ownerId : seekerId;
    }
}
