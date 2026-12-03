package com.project_x.interaction.messaging;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.service.InteractionEventProcessor;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Slf4j
@Component
@RequiredArgsConstructor
public class InteractionEventConsumer {

    private final ObjectMapper objectMapper;
    private final InteractionEventProcessor eventProcessor;
    private final FailedInteractionMessagePublisher failedMessagePublisher;

    @RabbitListener(
            queues = InteractionRabbitTopology.QUEUE,
            ackMode = "MANUAL"
    )
    public void consume(String payload, Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();

        try {
            InteractionEventMessage event = objectMapper.readValue(payload, InteractionEventMessage.class);
            eventProcessor.process(event);
            channel.basicAck(deliveryTag, false);
        } catch (Exception processingFailure) {
            routeFailure(payload, message, channel, deliveryTag, processingFailure);
        }
    }

    private void routeFailure(String payload, Message message, Channel channel, long deliveryTag, Exception processingFailure
    ) throws IOException {
        try {
            FailedInteractionMessagePublisher.RetryDestination destination =
                    failedMessagePublisher.publishForRetryOrDeadLetter(payload, message, processingFailure);

            channel.basicAck(deliveryTag, false);
            log.warn(
                    "Interaction message processing failed and was routed: messageId={}, destination={}, error={}",
                    message.getMessageProperties().getMessageId(),
                    destination.deadLetter() ? "dead-letter" : destination.routingKey(),
                    processingFailure.getMessage()
            );
        } catch (RuntimeException routingFailure) {
            log.error(
                    "Interaction message could not be routed after processing failure; it will be requeued: messageId={}",
                    message.getMessageProperties().getMessageId(),
                    routingFailure
            );
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
