package com.project_x.messaging.service;

import com.project_x.messaging.dto.response.MessageHistoryMeta;
import com.project_x.messaging.dto.response.MessageResponse;

import java.util.List;

public record MessageHistory(
        List<MessageResponse> messages,
        MessageHistoryMeta meta
) {
}
