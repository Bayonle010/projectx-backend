package com.project_x.messaging.projection;

import java.util.UUID;

/** One inbox row: which conversation, and how many of its messages the viewer has not read. */
public interface InboxRowProjection {
    UUID getId();

    Long getUnreadCount();
}
