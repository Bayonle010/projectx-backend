package com.project_x.messaging.reminder;

import com.project_x.core.messaging.ConfirmedRabbitPublisher;
import com.project_x.messaging.event.MessageSentEvent;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Puts a reminder in the RabbitMQ wait queue for every new message, once its
 * transaction commits. Publishing runs on a background thread so a slow or
 * unreachable broker never delays the send request.
 *
 * <p>Best effort: if RabbitMQ is down, that message gets no reminder. Nothing
 * is written to the database for scheduling.</p>
 */
@Slf4j
@Component
public class MessageReminderScheduler {

    static final int MAX_PENDING_PUBLISHES = 1_000;

    private final ConfirmedRabbitPublisher publisher;
    private final ObjectMapper objectMapper;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(MAX_PENDING_PUBLISHES),
            runnable -> new Thread(runnable, "message-reminder-publisher")
    );

    public MessageReminderScheduler(ConfirmedRabbitPublisher publisher, ObjectMapper objectMapper) {
        this.publisher = publisher;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMessageSent(MessageSentEvent event) {
        schedule(new MessageReminderPayload(event.messageId(), 1));
    }

    /** Queues a check {@link MessageReminderTopology#DELAY} from now. */
    public void schedule(MessageReminderPayload payload) {
        try {
            executor.execute(() -> publish(payload));
        } catch (RejectedExecutionException exception) {
            log.warn("Reminder for message {} dropped: publish queue is full", payload.messageId());
        }
    }

    void publish(MessageReminderPayload payload) {
        try {
            publisher.publish(
                    MessageReminderTopology.EXCHANGE,
                    MessageReminderTopology.WAIT_ROUTING_KEY,
                    objectMapper.writeValueAsString(payload),
                    UUID.randomUUID().toString(),
                    Map.of()
            );
        } catch (RuntimeException exception) {
            log.warn("Could not schedule the unread reminder for message {}", payload.messageId(), exception);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
