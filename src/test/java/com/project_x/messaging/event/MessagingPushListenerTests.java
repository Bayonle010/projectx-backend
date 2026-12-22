package com.project_x.messaging.event;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MessagingPushListenerTests {

    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final MessagingPushListener listener = new MessagingPushListener(messagingTemplate);

    @Test
    void oneFailedPushDoesNotStopTheRest() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        doThrow(new MessagingException("broker down"))
                .when(messagingTemplate).convertAndSendToUser(eq(first.toString()), eq(MessagingDestinations.MESSAGES), eq((Object) "a"));

        listener.onPush(new MessagingPushEvent(List.of(
                new MessagingPush(first, MessagingDestinations.MESSAGES, "a"),
                new MessagingPush(second, MessagingDestinations.RECEIPTS, "b")
        )));

        verify(messagingTemplate).convertAndSendToUser(second.toString(), MessagingDestinations.RECEIPTS, "b");
    }
}
