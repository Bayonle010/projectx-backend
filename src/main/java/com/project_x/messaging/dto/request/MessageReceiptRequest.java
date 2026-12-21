package com.project_x.messaging.dto.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** "Everything up to and including this message" — one call covers many messages. */
public record MessageReceiptRequest(
        @NotNull(message = "upToMessageId is required")
        UUID upToMessageId
) {
}
