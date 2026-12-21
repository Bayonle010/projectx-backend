package com.project_x.messaging.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends messaging pushes over the socket only after the transaction commits,
 * so a client is never told about a message that was rolled back and a REST
 * fetch right after a push always sees the data.
 *
 * <p>A push is best effort: a user with no open session simply gets nothing
 * and catches up through the REST endpoints. A failure is logged and never
 * affects the request that caused it.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MessagingPushListener {

    private final SimpMessagingTemplate messagingTemplate;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPush(MessagingPushEvent event) {
        for (MessagingPush push : event.pushes()) {
            try {
                // The STOMP principal's name is the user id, so this reaches all of that user's sessions.
                messagingTemplate.convertAndSendToUser(push.userId().toString(), push.destination(), push.payload());
            } catch (RuntimeException exception) {
                log.warn("Could not push {} to user {}", push.destination(), push.userId(), exception);
            }
        }
    }
}
