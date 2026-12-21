package com.project_x.messaging.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;

import java.util.UUID;

public interface MessageService {

    SendMessageResult send(UUID conversationId, SendMessageRequest request, AuthenticationIdentity authenticationIdentity);

    MessageHistory fetchHistory(UUID conversationId, UUID before, int limit, AuthenticationIdentity authenticationIdentity);
}
