package com.project_x.messaging.event;

import java.util.List;

/** Pushes built inside a transaction, sent by {@link MessagingPushListener} once it commits. */
public record MessagingPushEvent(List<MessagingPush> pushes) {

    public MessagingPushEvent {
        pushes = List.copyOf(pushes);
    }
}
