package com.project_x.messaging.dto.response;

import lombok.Builder;

import java.util.UUID;

@Builder
public record ConversationListingResponse(
        UUID id,
        String friendlyId,
        String address,
        String thumbnailUrl
) {
}
