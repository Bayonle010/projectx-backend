package com.project_x.messaging.enums;

/**
 * Server-side delivery state of a message. PENDING and FAILED exist only on
 * the sender's device, before the server has saved the message.
 */
public enum MessageStatus {
    SENT,
    DELIVERED,
    READ
}
