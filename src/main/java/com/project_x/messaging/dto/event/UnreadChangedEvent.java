package com.project_x.messaging.dto.event;

import com.project_x.messaging.dto.response.UnreadSummaryResponse;

import java.util.UUID;

/**
 * Pushed to {@code /user/queue/unread} for a reader after they read messages,
 * so their other devices clear the same badges. Values are totals to set,
 * not amounts to subtract.
 */
public record UnreadChangedEvent(
        UUID conversationId,
        long unreadCount,
        UnreadSummaryResponse totalUnread
) {
}
