package com.project_x.messaging.service;

import com.project_x.messaging.dto.response.ConversationResponse;

/** The conversation plus whether this call created it. */
public record StartConversationResult(
        ConversationResponse conversation,
        boolean created
) {
}
