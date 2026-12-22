package com.project_x.messaging.reminder;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MessageReminderConsumerTests {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();
    private final MessageReminderService reminderService = mock(MessageReminderService.class);
    private final MessageReminderMailer mailer = mock(MessageReminderMailer.class);
    private final MessageReminderScheduler scheduler = mock(MessageReminderScheduler.class);
    private final MessageReminderConsumer consumer =
            new MessageReminderConsumer(objectMapper, reminderService, mailer, scheduler);

    private final UUID messageId = UUID.randomUUID();
    private final MessageReminderEmail email = new MessageReminderEmail(UUID.randomUUID(), Instant.now(),
            "tunde@example.com", "Tunde", "Ada", "Yaba, Lagos", "Hi", 1);

    @Test
    void sendsTheEmailWhenTheClaimSucceeds() {
        when(reminderService.claim(messageId)).thenReturn(Optional.of(email));

        consumer.handle(body(1));

        verify(mailer).send(email);
        verifyNoInteractions(scheduler);
    }

    @Test
    void sendsNothingWhenThereIsNothingToClaim() {
        when(reminderService.claim(messageId)).thenReturn(Optional.empty());

        consumer.handle(body(1));

        verifyNoInteractions(mailer, scheduler);
    }

    @Test
    void failedEmailReleasesTheClaimAndTriesAgainLater() {
        when(reminderService.claim(messageId)).thenReturn(Optional.of(email));
        doThrow(new RuntimeException("ZeptoMail down")).when(mailer).send(email);

        consumer.handle(body(1));

        verify(reminderService).release(email);
        verify(scheduler).schedule(new MessageReminderPayload(messageId, 2));
    }

    @Test
    void databaseFailureTriesAgainLater() {
        when(reminderService.claim(messageId)).thenThrow(new RuntimeException("Neon unreachable"));

        consumer.handle(body(2));

        verify(scheduler).schedule(new MessageReminderPayload(messageId, 3));
        verifyNoInteractions(mailer);
    }

    @Test
    void givesUpAfterTheLastAttempt() {
        when(reminderService.claim(messageId)).thenReturn(Optional.of(email));
        doThrow(new RuntimeException("ZeptoMail down")).when(mailer).send(email);

        consumer.handle(body(MessageReminderConsumer.MAX_ATTEMPTS));

        verify(reminderService).release(email);
        verify(scheduler, never()).schedule(any());
    }

    @Test
    void unreadableBodyIsDropped() {
        consumer.handle("not json");

        verifyNoInteractions(reminderService, mailer, scheduler);
    }

    private String body(int attempt) {
        return objectMapper.writeValueAsString(new MessageReminderPayload(messageId, attempt));
    }
}
