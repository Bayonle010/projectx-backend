package com.project_x.messaging.projection;

import java.util.UUID;

public interface ConversationParticipantsProjection {
    UUID getSeekerId();

    UUID getOwnerId();
}
