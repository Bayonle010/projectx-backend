package com.project_x.messaging.dto.response;

import com.project_x.messaging.enums.ConversationParticipantRole;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record ConversationResponse(
        UUID id,
        ConversationParticipantRole myRole,
        ConversationParticipantResponse counterpart,
        ConversationListingResponse listing,
        ConversationLastMessageResponse lastMessage,
        long unreadCount,
        Instant createdAt
) {
}
