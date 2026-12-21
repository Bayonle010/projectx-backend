package com.project_x.messaging.dto.response;

import com.project_x.messaging.enums.ConversationParticipantRole;
import lombok.Builder;

import java.util.UUID;

@Builder
public record ConversationParticipantResponse(
        UUID id,
        String firstName,
        String lastName,
        String avatar,
        ConversationParticipantRole role
) {
}
