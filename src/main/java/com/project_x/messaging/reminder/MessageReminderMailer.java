package com.project_x.messaging.reminder;

import com.project_x.notification.email.EmailSender;
import com.project_x.notification.model.MessageType;
import com.project_x.notification.model.Param;
import com.project_x.notification.service.MessagingHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Sends the unread reminder through the app's existing email pipeline. */
@Component
public class MessageReminderMailer {

    static final String TEMPLATE = "message-reminder";

    private final MessagingHandler messagingHandler;
    private final String appBaseUrl;
    private final String conversationPath;

    public MessageReminderMailer(
            MessagingHandler messagingHandler,
            @Value("${app.base-url}") String appBaseUrl,
            @Value("${app.messaging.reminder.conversation-path:/messages/{conversationId}}") String conversationPath
    ) {
        this.messagingHandler = messagingHandler;
        this.appBaseUrl = appBaseUrl;
        this.conversationPath = conversationPath;
    }

    public void send(MessageReminderEmail email) {
        String messages = email.unreadCount() > 1 ? email.unreadCount() + " messages" : "a message";
        String subject = email.senderFirstName() + " sent you " + messages + " on Projectx";

        List<Param> params = new ArrayList<>();
        add(params, "recipientName", email.recipientFirstName());
        add(params, "senderName", email.senderFirstName());
        add(params, "listingAddress", email.listingAddress());
        add(params, "preview", email.preview());
        add(params, "unreadSummary", email.unreadCount() > 1 ? email.unreadCount() + " unread messages" : null);
        add(params, "conversationUrl", conversationUrl(email));

        // Already on a background consumer thread, so the email is sent synchronously.
        messagingHandler.sendEmailNotificationToQueue(
                List.of(email.recipientEmail()), new ArrayList<>(), new ArrayList<>(),
                MessageType.Template, TEMPLATE, subject, EmailSender.NOTIFICATION, params, false);
    }

    String conversationUrl(MessageReminderEmail email) {
        String base = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        return base + conversationPath.replace("{conversationId}", email.conversationId().toString());
    }

    /** The template factory drops empty values, so leave them out rather than send blanks. */
    private static void add(List<Param> params, String name, String value) {
        if (value != null && !value.isBlank()) {
            params.add(new Param(name, value));
        }
    }
}
