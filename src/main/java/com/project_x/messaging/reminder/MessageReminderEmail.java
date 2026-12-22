package com.project_x.messaging.reminder;

import java.time.Instant;
import java.util.UUID;

/** Everything needed to send one reminder email, read inside the claiming transaction. */
public record MessageReminderEmail(
        UUID conversationId,
        Instant claimedAt,
        String recipientEmail,
        String recipientFirstName,
        String senderFirstName,
        String listingAddress,
        String preview,
        long unreadCount
) {
}
