package com.project_x.notification.email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Map;

/** The From address for each {@link EmailSender}, from {@code app.mail.senders}. */
@Component
public class EmailSenderAddresses {

    private final Map<EmailSender, String> addresses = new EnumMap<>(EmailSender.class);

    public EmailSenderAddresses(
            @Value("${app.mail.senders.transaction}") String transaction,
            @Value("${app.mail.senders.notification}") String notification,
            @Value("${app.mail.senders.support}") String support
    ) {
        addresses.put(EmailSender.TRANSACTION, transaction);
        addresses.put(EmailSender.NOTIFICATION, notification);
        addresses.put(EmailSender.SUPPORT, support);
    }

    public String address(EmailSender sender) {
        if (sender == null) {
            throw new IllegalArgumentException("Email sender is required");
        }
        return addresses.get(sender);
    }
}
