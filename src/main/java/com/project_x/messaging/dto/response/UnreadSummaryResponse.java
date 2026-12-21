package com.project_x.messaging.dto.response;

/** Totals for the Messages menu badge. */
public record UnreadSummaryResponse(
        long unreadMessages,
        long unreadConversations
) {
}
