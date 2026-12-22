package com.project_x.messaging.event;

/**
 * User destinations for messaging pushes. The server sends to these; a client
 * subscribes with the {@code /user} prefix, for example
 * {@code /user/queue/messages}.
 */
public final class MessagingDestinations {

    public static final String MESSAGES = "/queue/messages";
    public static final String RECEIPTS = "/queue/receipts";
    public static final String UNREAD = "/queue/unread";
    public static final String TYPING = "/queue/typing";

    private MessagingDestinations() {
    }
}
