package com.project_x.messaging.reminder;

import com.project_x.notification.email.EmailSender;
import com.project_x.notification.model.MessageType;
import com.project_x.notification.model.Param;
import com.project_x.notification.service.MessagingHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MessageReminderMailerTests {

    private final MessagingHandler messagingHandler = mock(MessagingHandler.class);
    private final MessageReminderMailer mailer =
            new MessageReminderMailer(messagingHandler, "https://dev.helloabodr.com/", "/messages/{conversationId}");

    private final UUID conversationId = UUID.randomUUID();

    @Test
    void sendsTheTemplateWithALinkToTheConversation() {
        mailer.send(email(3, "Herbert Macaulay Way, Yaba"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Param>> params = ArgumentCaptor.forClass(List.class);
        verify(messagingHandler).sendEmailNotificationToQueue(
                eq(List.of("tunde@example.com")), anyList(), anyList(), eq(MessageType.Template),
                eq(MessageReminderMailer.TEMPLATE), eq("Ada sent you 3 messages on Projectx"), eq(EmailSender.NOTIFICATION),
                params.capture(), eq(false));
        Map<String, String> values = params.getValue().stream().collect(Collectors.toMap(Param::getName, Param::getValue));
        assertThat(values)
                .containsEntry("recipientName", "Tunde")
                .containsEntry("senderName", "Ada")
                .containsEntry("listingAddress", "Herbert Macaulay Way, Yaba")
                .containsEntry("preview", "Is it <b>available</b>?")
                .containsEntry("unreadSummary", "3 unread messages")
                .containsEntry("conversationUrl", "https://dev.helloabodr.com/messages/" + conversationId);
    }

    @Test
    void oneMessageReadsNaturallyAndEmptyValuesAreLeftOut() {
        mailer.send(email(1, null));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Param>> params = ArgumentCaptor.forClass(List.class);
        verify(messagingHandler).sendEmailNotificationToQueue(any(), any(), any(), any(), any(),
                eq("Ada sent you a message on Projectx"), any(), params.capture(), eq(false));
        assertThat(params.getValue()).extracting(Param::getName)
                .doesNotContain("listingAddress", "unreadSummary");
    }

    @Test
    void templateRendersAndEscapesMessageText() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        // The app renders with Spring's engine (SpEL), so the test does too.
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        Context context = new Context();
        context.setVariables(Map.of(
                "recipientName", "Tunde",
                "senderName", "Ada",
                "listingAddress", "Herbert Macaulay Way, Yaba",
                "preview", "Is it <b>available</b>?",
                "conversationUrl", "https://dev.helloabodr.com/messages/" + conversationId,
                "currentYear", "2026"));

        String html = engine.process(MessageReminderMailer.TEMPLATE, context);

        assertThat(html)
                .contains("Hi Tunde,")
                .contains("<strong>Ada</strong> sent you a message")
                .contains("Herbert Macaulay Way, Yaba")
                .contains("Is it &lt;b&gt;available&lt;/b&gt;?")
                .contains("href=\"https://dev.helloabodr.com/messages/" + conversationId + "\"")
                .doesNotContain("unread messages in this conversation");
    }

    private MessageReminderEmail email(long unread, String address) {
        return new MessageReminderEmail(conversationId, Instant.now(), "tunde@example.com", "Tunde", "Ada",
                address, "Is it <b>available</b>?", unread);
    }
}
