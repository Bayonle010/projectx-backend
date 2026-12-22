package com.project_x.messaging.reminder;

import java.time.Duration;

/**
 * RabbitMQ names for unread-message reminders. A reminder waits in
 * {@link #WAIT_QUEUE} until its time-to-live runs out; RabbitMQ then moves it
 * to {@link #DUE_QUEUE}, where {@link MessageReminderConsumer} checks it.
 */
public final class MessageReminderTopology {

    /**
     * How long a message may stay unread before an email. RabbitMQ refuses to
     * redeclare a queue with a different TTL, so changing this means deleting
     * the wait queue in RabbitMQ first.
     */
    public static final Duration DELAY = Duration.ofMinutes(15);

    public static final String EXCHANGE = "projectx.messaging.reminder.exchange";
    public static final String WAIT_ROUTING_KEY = "message.reminder.wait";
    public static final String WAIT_QUEUE = "projectx.messaging.reminder.wait.queue";
    public static final String DUE_ROUTING_KEY = "message.reminder.due";
    public static final String DUE_QUEUE = "projectx.messaging.reminder.due.queue";

    private MessageReminderTopology() {
    }
}
