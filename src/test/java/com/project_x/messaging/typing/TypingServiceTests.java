package com.project_x.messaging.typing;

import com.project_x.messaging.dto.event.TypingEvent;
import com.project_x.messaging.dto.request.TypingRequest;
import com.project_x.messaging.event.MessagingDestinations;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class TypingServiceTests {

    private final ConversationParticipantCache participantCache = mock(ConversationParticipantCache.class);
    private final TypingThrottle throttle = mock(TypingThrottle.class);
    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final TypingService service = new TypingService(participantCache, throttle, messagingTemplate);

    private final UUID seekerId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private final UUID conversationId = UUID.randomUUID();

    @Test
    void forwardsTypingToTheOtherParticipant() {
        when(participantCache.find(conversationId)).thenReturn(Optional.of(new ConversationParticipants(seekerId, ownerId)));
        when(throttle.shouldForward(seekerId, conversationId, true)).thenReturn(true);

        service.relay(seekerId, new TypingRequest(conversationId, true));

        verify(messagingTemplate).convertAndSendToUser(
                ownerId.toString(), MessagingDestinations.TYPING, new TypingEvent(conversationId, seekerId, true));
    }

    @Test
    void ownerTypingGoesToSeeker() {
        when(participantCache.find(conversationId)).thenReturn(Optional.of(new ConversationParticipants(seekerId, ownerId)));
        when(throttle.shouldForward(ownerId, conversationId, false)).thenReturn(true);

        service.relay(ownerId, new TypingRequest(conversationId, false));

        verify(messagingTemplate).convertAndSendToUser(
                seekerId.toString(), MessagingDestinations.TYPING, new TypingEvent(conversationId, ownerId, false));
    }

    @Test
    void dropsEventFromNonParticipant() {
        UUID stranger = UUID.randomUUID();
        when(participantCache.find(conversationId)).thenReturn(Optional.of(new ConversationParticipants(seekerId, ownerId)));

        service.relay(stranger, new TypingRequest(conversationId, true));

        verifyNoInteractions(throttle, messagingTemplate);
    }

    @Test
    void dropsEventForUnknownConversation() {
        when(participantCache.find(conversationId)).thenReturn(Optional.empty());

        service.relay(seekerId, new TypingRequest(conversationId, true));

        verifyNoInteractions(throttle, messagingTemplate);
    }

    @Test
    void dropsThrottledEvent() {
        when(participantCache.find(conversationId)).thenReturn(Optional.of(new ConversationParticipants(seekerId, ownerId)));
        when(throttle.shouldForward(seekerId, conversationId, true)).thenReturn(false);

        service.relay(seekerId, new TypingRequest(conversationId, true));

        verify(messagingTemplate, never()).convertAndSendToUser(anyString(), anyString(), any(Object.class));
    }

    @Test
    void dropsIncompleteRequest() {
        service.relay(seekerId, new TypingRequest(null, true));
        service.relay(seekerId, new TypingRequest(conversationId, null));
        service.relay(seekerId, null);

        verifyNoInteractions(participantCache, throttle, messagingTemplate);
    }
}
