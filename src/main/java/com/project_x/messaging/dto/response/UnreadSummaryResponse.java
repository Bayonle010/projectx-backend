package com.project_x.messaging.dto.response;

import com.project_x.messaging.projection.UnreadSummaryProjection;

/** Totals for the Messages menu badge. */
public record UnreadSummaryResponse(
        long unreadMessages,
        long unreadConversations
) {

    /** A user with no unread messages gets a row of nulls, or no row; both become zero. */
    public static UnreadSummaryResponse from(UnreadSummaryProjection summary) {
        if (summary == null) {
            return new UnreadSummaryResponse(0, 0);
        }
        return new UnreadSummaryResponse(
                summary.getUnreadMessages() == null ? 0 : summary.getUnreadMessages(),
                summary.getUnreadConversations() == null ? 0 : summary.getUnreadConversations()
        );
    }
}
