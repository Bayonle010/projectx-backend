package com.project_x.messaging.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record SendMessageRequest(
        @NotNull(message = "clientMessageId is required")
        UUID clientMessageId,

        @NotBlank(message = "Message text is required")
        @Size(max = 2000, message = "Message text must be at most 2000 characters")
        String body
) {
}
