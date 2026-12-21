package com.project_x.messaging.projection;

public interface UnreadSummaryProjection {
    Long getUnreadMessages();

    Long getUnreadConversations();
}
