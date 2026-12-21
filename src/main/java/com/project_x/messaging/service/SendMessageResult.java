package com.project_x.messaging.service;

import com.project_x.messaging.dto.response.MessageResponse;

/** The saved message plus whether this call stored it (false for a retry). */
public record SendMessageResult(
        MessageResponse message,
        boolean created
) {
}
