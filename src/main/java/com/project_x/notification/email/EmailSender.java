package com.project_x.notification.email;

/**
 * Which address an email is sent from. Each maps to an address in
 * {@code app.mail.senders} (see {@link EmailSenderAddresses}).
 */
public enum EmailSender {
    /** Account and security emails: OTP codes, verification, password reset. */
    TRANSACTION,
    /** Activity alerts, such as unread message reminders. */
    NOTIFICATION,
    /** Emails a user is expected to reply to. */
    SUPPORT
}
