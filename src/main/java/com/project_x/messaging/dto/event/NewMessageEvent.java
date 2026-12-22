package com.project_x.messaging.dto.event;

import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;

/**
 * Pushed to {@code /user/queue/messages} when a message is stored. Both
 * participants get it, each from their own point of view: the recipient to
 * show the message, the sender's other devices to stay in sync.
 *
 * @param message      the message, with {@code mine} set for this receiver
 * @param conversation the inbox row as this receiver sees it, unread count included
 * @param totalUnread  the receiver's Messages badge totals
 */
public record NewMessageEvent(
        MessageResponse message,
        ConversationResponse conversation,
        UnreadSummaryResponse totalUnread
) {
}
