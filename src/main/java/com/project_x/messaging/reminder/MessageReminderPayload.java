package com.project_x.messaging.reminder;

import java.util.UUID;

/**
 * The body of a reminder in RabbitMQ.
 *
 * @param attempt 1 for the first check; higher after an email failed and was rescheduled
 */
public record MessageReminderPayload(UUID messageId, int attempt) {
}
