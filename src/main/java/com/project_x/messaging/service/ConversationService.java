package com.project_x.messaging.service;

import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;

import java.util.UUID;

public interface ConversationService {

    StartConversationResult start(UUID listingId, AuthenticationIdentity authenticationIdentity);

    ConversationResponse fetch(UUID conversationId, AuthenticationIdentity authenticationIdentity);

    CursorPage<ConversationResponse> fetchInbox(String cursor, Integer limit, String search, AuthenticationIdentity authenticationIdentity);

    UnreadSummaryResponse fetchUnreadSummary(AuthenticationIdentity authenticationIdentity);
}
