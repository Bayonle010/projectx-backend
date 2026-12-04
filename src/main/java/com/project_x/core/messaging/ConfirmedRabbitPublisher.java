package com.project_x.core.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Application-wide RabbitMQ publisher for any feature that requires a
 * persistent message and a broker confirmation before delivery is accepted.
 */
@Component
public class ConfirmedRabbitPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final long confirmationTimeoutMilliseconds;

    public ConfirmedRabbitPublisher(
            RabbitTemplate rabbitTemplate,
            @Value("${app.messaging.publisher-confirm-timeout-ms:5000}")
            long confirmationTimeoutMilliseconds
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.confirmationTimeoutMilliseconds = confirmationTimeoutMilliseconds;
    }

    public void publish(
            String exchange,
            String routingKey,
            String payload,
            String messageId,
            Map<String, Object> headers
    ) {
        CorrelationData correlationData = new CorrelationData(messageId);

        rabbitTemplate.convertAndSend(
                exchange,
                routingKey,
                payload,
                message -> {
                    message.getMessageProperties().setMessageId(messageId);
                    message.getMessageProperties().setDeliveryMode(
                            MessageDeliveryMode.PERSISTENT
                    );
                    headers.forEach((name, value) -> message.getMessageProperties().setHeader(name, value));
                    return message;
                },
                correlationData
        );

        try {
            CorrelationData.Confirm confirmation = correlationData.getFuture().get(confirmationTimeoutMilliseconds, TimeUnit.MILLISECONDS);

            if (!confirmation.ack()) {
                throw new AmqpException("RabbitMQ rejected message " + messageId + ": " + confirmation.reason());
            }

            if (correlationData.getReturned() != null) {
                throw new AmqpException("RabbitMQ returned unroutable message " + messageId);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AmqpException(
                    "Interrupted while awaiting RabbitMQ confirmation",
                    exception
            );
        } catch (java.util.concurrent.ExecutionException
                 | java.util.concurrent.TimeoutException exception) {
            throw new AmqpException(
                    "RabbitMQ did not confirm message " + messageId,
                    exception
            );
        }
    }
}
