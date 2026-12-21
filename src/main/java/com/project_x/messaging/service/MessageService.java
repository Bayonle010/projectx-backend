package com.project_x.messaging.service;

import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.dto.response.MessageResponse;

import java.util.UUID;

public interface MessageService {

    SendMessageResult send(UUID conversationId, SendMessageRequest request, AuthenticationIdentity authenticationIdentity);

    CursorPage<MessageResponse> fetchHistory(UUID conversationId, String cursor, Integer limit, AuthenticationIdentity authenticationIdentity);
}
