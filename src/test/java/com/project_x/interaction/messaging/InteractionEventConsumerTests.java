package com.project_x.interaction.messaging;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventProcessor;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InteractionEventConsumerTests {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private InteractionEventProcessor eventProcessor;
    private FailedInteractionMessagePublisher failedMessagePublisher;
    private Channel channel;
    private InteractionEventConsumer consumer;

    @BeforeEach
    void setUp() {
        eventProcessor = mock(InteractionEventProcessor.class);
        failedMessagePublisher = mock(FailedInteractionMessagePublisher.class);
        channel = mock(Channel.class);
        consumer = new InteractionEventConsumer(
                objectMapper,
                eventProcessor,
                failedMessagePublisher
        );
    }

    @Test
    void acknowledgesOnlyAfterInteractionIsProcessed() throws Exception {
        InteractionEventMessage event = event();
        Message message = message(event.eventId(), 12L);

        consumer.consume(objectMapper.writeValueAsString(event), message, channel);

        verify(eventProcessor).process(event);
        verify(channel).basicAck(12L, false);
        verify(channel, never()).basicNack(any(Long.class), any(Boolean.class), any(Boolean.class));
    }

    @Test
    void confirmsRetryRoutingBeforeAcknowledgingFailedMessage() throws Exception {
        InteractionEventMessage event = event();
        String payload = objectMapper.writeValueAsString(event);
        Message message = message(event.eventId(), 27L);
        IllegalStateException failure = new IllegalStateException("Database unavailable");
        doThrow(failure).when(eventProcessor).process(event);
        when(failedMessagePublisher.publishForRetryOrDeadLetter(
                payload,
                message,
                failure
        )).thenReturn(new FailedInteractionMessagePublisher.RetryDestination(
                InteractionRabbitTopology.RETRY_EXCHANGE,
                InteractionRabbitTopology.RETRY_30_SECONDS_ROUTING_KEY,
                false
        ));

        consumer.consume(payload, message, channel);

        verify(failedMessagePublisher).publishForRetryOrDeadLetter(
                payload,
                message,
                failure
        );
        verify(channel).basicAck(27L, false);
        verify(channel, never()).basicNack(any(Long.class), any(Boolean.class), any(Boolean.class));
    }

    @Test
    void requeuesOriginalMessageWhenRetryRoutingCannotBeConfirmed() throws Exception {
        InteractionEventMessage event = event();
        String payload = objectMapper.writeValueAsString(event);
        Message message = message(event.eventId(), 31L);
        doThrow(new IllegalStateException("Database unavailable"))
                .when(eventProcessor)
                .process(event);
        doThrow(new IllegalStateException("Rabbit confirmation failed"))
                .when(failedMessagePublisher)
                .publishForRetryOrDeadLetter(any(), any(), any());

        consumer.consume(payload, message, channel);

        verify(channel).basicNack(31L, false, true);
        verify(channel, never()).basicAck(any(Long.class), any(Boolean.class));
    }

    private InteractionEventMessage event() {
        return new InteractionEventMessage(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                InteractionType.VIEW_DETAILS,
                Instant.now(),
                Map.of()
        );
    }

    private Message message(UUID eventId, long deliveryTag) {
        MessageProperties properties = new MessageProperties();
        properties.setMessageId(eventId.toString());
        properties.setDeliveryTag(deliveryTag);
        return new Message(new byte[0], properties);
    }
}
