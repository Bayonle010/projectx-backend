package com.project_x.messaging.entity;

import com.project_x.messaging.enums.MessageStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class MessageStatusTests {

    @Test
    void statusFollowsTheFurthestTimestamp() {
        Message message = Message.builder().createdAt(Instant.now()).build();
        assertThat(message.getStatus()).isEqualTo(MessageStatus.SENT);

        message.setDeliveredAt(Instant.now());
        assertThat(message.getStatus()).isEqualTo(MessageStatus.DELIVERED);

        message.setReadAt(Instant.now());
        assertThat(message.getStatus()).isEqualTo(MessageStatus.READ);
    }
}
