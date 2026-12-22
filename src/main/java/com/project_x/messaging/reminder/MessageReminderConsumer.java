package com.project_x.messaging.reminder;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Optional;

/**
 * Handles reminders whose 15 minutes are up. A failure is retried by sending
 * the reminder through the wait queue again, so it is checked another 15
 * minutes later, up to {@link #MAX_ATTEMPTS} times. Every delivery is acked.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessageReminderConsumer {

    static final int MAX_ATTEMPTS = 3;

    private final ObjectMapper objectMapper;
    private final MessageReminderService reminderService;
    private final MessageReminderMailer mailer;
    private final MessageReminderScheduler scheduler;

    @RabbitListener(queues = MessageReminderTopology.DUE_QUEUE, ackMode = "MANUAL")
    public void consume(String body, Message message, Channel channel) throws IOException {
        try {
            handle(body);
        } finally {
            channel.basicAck(message.getMessageProperties().getDeliveryTag(), false);
        }
    }

    void handle(String body) {
        MessageReminderPayload payload;
        try {
            payload = objectMapper.readValue(body, MessageReminderPayload.class);
        } catch (RuntimeException unreadable) {
            log.warn("Dropped an unreadable message reminder: {}", body, unreadable);
            return;
        }

        Optional<MessageReminderEmail> email;
        try {
            email = reminderService.claim(payload.messageId());
        } catch (RuntimeException failure) {
            retryLater(payload, failure);
            return;
        }
        if (email.isEmpty()) {
            return;
        }

        try {
            mailer.send(email.get());
        } catch (RuntimeException failure) {
            try {
                reminderService.release(email.get());
            } catch (RuntimeException releaseFailure) {
                log.warn("Could not release the reminder claim for conversation {}",
                        email.get().conversationId(), releaseFailure);
            }
            retryLater(payload, failure);
        }
    }

    private void retryLater(MessageReminderPayload payload, RuntimeException failure) {
        if (payload.attempt() >= MAX_ATTEMPTS) {
            log.error("Gave up on the unread reminder for message {} after {} attempts",
                    payload.messageId(), payload.attempt(), failure);
            return;
        }
        log.warn("Unread reminder for message {} failed on attempt {}; retrying later",
                payload.messageId(), payload.attempt(), failure);
        scheduler.schedule(new MessageReminderPayload(payload.messageId(), payload.attempt() + 1));
    }
}
