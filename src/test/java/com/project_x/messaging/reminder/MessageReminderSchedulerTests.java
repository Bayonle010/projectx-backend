package com.project_x.messaging.reminder;

import com.project_x.core.messaging.ConfirmedRabbitPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MessageReminderSchedulerTests {

    private final ConfirmedRabbitPublisher rabbitPublisher = mock(ConfirmedRabbitPublisher.class);
    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final MessageReminderScheduler scheduler = new MessageReminderScheduler(rabbitPublisher, objectMapper);

    @Test
    void publishesToTheWaitQueueAsJson() {
        UUID messageId = UUID.randomUUID();

        scheduler.publish(new MessageReminderPayload(messageId, 1));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(rabbitPublisher).publish(eq(MessageReminderTopology.EXCHANGE), eq(MessageReminderTopology.WAIT_ROUTING_KEY),
                body.capture(), anyString(), anyMap());
        assertThat(objectMapper.readValue(body.getValue(), MessageReminderPayload.class))
                .isEqualTo(new MessageReminderPayload(messageId, 1));
    }

    @Test
    void brokerFailureIsLoggedNotThrown() {
        doThrow(new AmqpException("broker down")).when(rabbitPublisher).publish(any(), any(), any(), any(), any());

        assertThatCode(() -> scheduler.publish(new MessageReminderPayload(UUID.randomUUID(), 1))).doesNotThrowAnyException();
    }
}
