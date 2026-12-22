package com.project_x.notification.service;

import com.project_x.notification.email.AsyncEmailService;
import com.project_x.notification.email.EmailService;
import com.project_x.notification.model.MessageType;
import com.project_x.notification.model.SendEmail;
import com.project_x.notification.service.impl.MessagingHandlerImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class MessagingHandlerImplTests {

    private final EmailService emailService = mock(EmailService.class);
    private final AsyncEmailService asyncEmailService = mock(AsyncEmailService.class);
    private final MessagingHandlerImpl handler = new MessagingHandlerImpl(emailService, asyncEmailService);

    @Test
    void asyncEmailGoesToTheAsyncService() {
        handler.sendEmailNotificationToQueue(List.of("ada@example.com"), List.of(), List.of(),
                MessageType.Text, "otp: 123456", "Your code", "noreply@example.com", List.of(), true);

        ArgumentCaptor<SendEmail> email = ArgumentCaptor.forClass(SendEmail.class);
        verify(asyncEmailService).send(email.capture());
        assertThat(email.getValue().getRecipientsEmails()).containsExactly("ada@example.com");
        assertThat(email.getValue().getSubject()).isEqualTo("Your code");
        verify(emailService, never()).sendEmailWithParamMap(any());
    }

    @Test
    void syncEmailIsSentDirectly() {
        handler.sendEmailNotificationToQueue(List.of("ada@example.com"), List.of(), List.of(),
                MessageType.Template, "message-reminder", "Ada sent you a message", null, List.of(), false);

        verify(emailService).sendEmailWithParamMap(any());
        verify(asyncEmailService, never()).send(any());
    }
}
