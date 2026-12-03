package com.project_x.interaction.messaging;

import com.project_x.core.messaging.ConfirmedRabbitPublisher;
import org.springframework.amqp.core.Message;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class FailedInteractionMessagePublisher {

    private static final int MAX_FAILURE_MESSAGE_LENGTH = 500;

    private final ConfirmedRabbitPublisher rabbitPublisher;

    public FailedInteractionMessagePublisher(ConfirmedRabbitPublisher rabbitPublisher) {
        this.rabbitPublisher = rabbitPublisher;
    }

    public RetryDestination publishForRetryOrDeadLetter(String payload, Message originalMessage, Exception failure) {

        int completedRetries = retryCount(originalMessage);
        RetryDestination destination = destinationFor(completedRetries);

        Map<String, Object> headers = new LinkedHashMap<>();
        headers.put(InteractionRabbitTopology.RETRY_COUNT_HEADER, completedRetries + 1);
        headers.put(InteractionRabbitTopology.LAST_FAILURE_HEADER, failureDescription(failure));

        String messageId = originalMessage.getMessageProperties().getMessageId();
        if (messageId == null || messageId.isBlank()) {
            messageId = "unknown-interaction-event";
        }

        rabbitPublisher.publish(
                destination.exchange(),
                destination.routingKey(),
                payload,
                messageId,
                headers
        );
        return destination;
    }

    private int retryCount(Message message) {
        Object value = message.getMessageProperties().getHeader(InteractionRabbitTopology.RETRY_COUNT_HEADER);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private RetryDestination destinationFor(int completedRetries) {
        return switch (completedRetries) {
            case 0 -> new RetryDestination(
                    InteractionRabbitTopology.RETRY_EXCHANGE,
                    InteractionRabbitTopology.RETRY_30_SECONDS_ROUTING_KEY,
                    false
            );
            case 1 -> new RetryDestination(
                    InteractionRabbitTopology.RETRY_EXCHANGE,
                    InteractionRabbitTopology.RETRY_5_MINUTES_ROUTING_KEY,
                    false
            );
            case 2 -> new RetryDestination(
                    InteractionRabbitTopology.RETRY_EXCHANGE,
                    InteractionRabbitTopology.RETRY_30_MINUTES_ROUTING_KEY,
                    false
            );
            default -> new RetryDestination(
                    InteractionRabbitTopology.DEAD_LETTER_EXCHANGE,
                    InteractionRabbitTopology.DEAD_LETTER_ROUTING_KEY,
                    true
            );
        };
    }

    private String failureDescription(Exception failure) {
        String message = failure.getClass().getSimpleName()
                + ": " + String.valueOf(failure.getMessage());
        return message.length() <= MAX_FAILURE_MESSAGE_LENGTH
                ? message
                : message.substring(0, MAX_FAILURE_MESSAGE_LENGTH);
    }

    public record RetryDestination(
            String exchange,
            String routingKey,
            boolean deadLetter
    ) {
    }
}
