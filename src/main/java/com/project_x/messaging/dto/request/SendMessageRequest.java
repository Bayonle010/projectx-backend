package com.project_x.messaging.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * A message is text, files, or both. {@code mediaIds} are finished uploads
 * of the sender's, in the order they should appear.
 */
public record SendMessageRequest(
        @NotNull(message = "clientMessageId is required")
        UUID clientMessageId,

        @Size(max = 2000, message = "Message text must be at most 2000 characters")
        String body,

        @Size(max = 10, message = "A message can have at most 10 files")
        List<UUID> mediaIds
) {
}
