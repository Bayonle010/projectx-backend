package com.project_x.messaging.typing;

import com.project_x.messaging.dto.event.TypingEvent;
import com.project_x.messaging.dto.request.TypingRequest;
import com.project_x.messaging.event.MessagingDestinations;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Relays typing indicators between the two participants. Nothing is stored,
 * and an event that is invalid, throttled or from a non-participant is
 * dropped without a reply: a typing dot is not worth an error.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TypingService {

    private final ConversationParticipantCache participantCache;
    private final TypingThrottle throttle;
    private final SimpMessagingTemplate messagingTemplate;

    public void relay(UUID userId, TypingRequest request) {
        if (request == null || request.conversationId() == null || request.typing() == null) {
            return;
        }

        Optional<ConversationParticipants> participants = participantCache.find(request.conversationId());
        if (participants.isEmpty() || !participants.get().includes(userId)) {
            log.debug("Dropped typing event from {} for conversation {}", userId, request.conversationId());
            return;
        }

        boolean typing = request.typing();
        if (!throttle.shouldForward(userId, request.conversationId(), typing)) {
            return;
        }

        messagingTemplate.convertAndSendToUser(
                participants.get().otherThan(userId).toString(),
                MessagingDestinations.TYPING,
                new TypingEvent(request.conversationId(), userId, typing)
        );
    }
}
