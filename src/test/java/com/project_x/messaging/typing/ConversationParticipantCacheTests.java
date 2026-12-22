package com.project_x.messaging.typing;

import com.project_x.messaging.projection.ConversationParticipantsProjection;
import com.project_x.messaging.repository.ConversationRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ConversationParticipantCacheTests {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final ConversationParticipantCache cache = new ConversationParticipantCache(conversationRepository);

    @Test
    void queriesEachConversationOnce() {
        UUID conversationId = UUID.randomUUID();
        ConversationParticipants participants = new ConversationParticipants(UUID.randomUUID(), UUID.randomUUID());
        when(conversationRepository.findParticipants(conversationId)).thenReturn(Optional.of(row(participants)));

        assertThat(cache.find(conversationId)).contains(participants);
        assertThat(cache.find(conversationId)).contains(participants);

        verify(conversationRepository, times(1)).findParticipants(conversationId);
    }

    @Test
    void remembersUnknownConversations() {
        UUID unknown = UUID.randomUUID();
        when(conversationRepository.findParticipants(unknown)).thenReturn(Optional.empty());

        assertThat(cache.find(unknown)).isEmpty();
        assertThat(cache.find(unknown)).isEmpty();

        verify(conversationRepository, times(1)).findParticipants(unknown);
    }

    private static ConversationParticipantsProjection row(ConversationParticipants participants) {
        return new ConversationParticipantsProjection() {
            @Override
            public UUID getSeekerId() {
                return participants.seekerId();
            }

            @Override
            public UUID getOwnerId() {
                return participants.ownerId();
            }
        };
    }
}
