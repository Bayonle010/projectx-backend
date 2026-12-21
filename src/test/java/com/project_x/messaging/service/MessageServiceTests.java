package com.project_x.messaging.service;

import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.messaging.service.impl.MessageServiceImpl;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageServiceTests {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final MessageRepository messageRepository = mock(MessageRepository.class);
    private final UserService userService = mock(UserService.class);

    private final MessageServiceImpl service = new MessageServiceImpl(conversationRepository, messageRepository, userService);

    private final User seeker = User.builder().id(UUID.randomUUID()).firstname("Ada").lastname("Seeker").build();
    private final User owner = User.builder().id(UUID.randomUUID()).firstname("Tunde").lastname("Owner").build();
    private final AuthenticationIdentity seekerIdentity = AuthenticationIdentity.builder().id(seeker.getId().toString()).build();
    private final Conversation conversation = Conversation.builder().id(UUID.randomUUID()).seeker(seeker).owner(owner).build();

    @BeforeEach
    void stubParticipant() {
        when(userService.fetchAuthenticatedUser(seekerIdentity)).thenReturn(seeker);
        when(conversationRepository.findForParticipant(conversation.getId(), seeker.getId()))
                .thenReturn(Optional.of(conversation));
    }

    @Test
    void savesNewMessageAndUpdatesConversationPreview() {
        UUID clientMessageId = UUID.randomUUID();
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), clientMessageId)).thenReturn(Optional.empty());
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);

        SendMessageResult result = service.send(
                conversation.getId(),
                new SendMessageRequest(clientMessageId, "  Hello, when can I\n come for an inspection?  "),
                seekerIdentity);

        assertThat(result.created()).isTrue();
        assertThat(result.message().body()).isEqualTo("Hello, when can I\n come for an inspection?");
        assertThat(result.message().status()).isEqualTo(MessageStatus.SENT);
        assertThat(result.message().mine()).isTrue();
        assertThat(result.message().clientMessageId()).isEqualTo(clientMessageId);
        verify(conversationRepository).updateLastMessage(
                eq(conversation.getId()), eq(result.message().id()), eq(seeker.getId()),
                eq("Hello, when can I come for an inspection?"), eq(result.message().createdAt()));
    }

    @Test
    void retryReturnsSavedMessageWithoutSavingAgain() {
        Message saved = message(conversation, seeker, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.of(saved));

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello"), seekerIdentity);

        assertThat(result.created()).isFalse();
        assertThat(result.message().id()).isEqualTo(saved.getId());
        verify(messageRepository, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
        verify(conversationRepository, never()).updateLastMessage(any(), any(), any(), any(), any());
    }

    @Test
    void concurrentRetryReturnsTheMessageThatWonTheInsert() {
        Message saved = message(conversation, seeker, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.empty(), Optional.of(saved));
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(0);

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello"), seekerIdentity);

        assertThat(result.created()).isFalse();
        assertThat(result.message().id()).isEqualTo(saved.getId());
        verify(conversationRepository, never()).updateLastMessage(any(), any(), any(), any(), any());
    }

    @Test
    void reusingClientMessageIdInAnotherConversationIsAConflict() {
        Conversation other = Conversation.builder().id(UUID.randomUUID()).build();
        Message saved = message(other, seeker, Instant.now());
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.of(saved));

        assertThatThrownBy(() -> service.send(
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello"), seekerIdentity))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void nonParticipantCannotSend() {
        UUID unknownConversation = UUID.randomUUID();
        when(conversationRepository.findForParticipant(unknownConversation, seeker.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.send(
                unknownConversation, new SendMessageRequest(UUID.randomUUID(), "Hello"), seekerIdentity))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void historyReportsOlderPageUsingExtraRow() {
        List<Message> rows = IntStream.range(0, 4)
                .mapToObj(index -> message(conversation, index % 2 == 0 ? seeker : owner,
                        Instant.parse("2026-12-21T09:00:00Z").minusSeconds(index)))
                .toList();
        when(messageRepository.findLatest(conversation.getId(), 4)).thenReturn(rows);

        MessageHistory history = service.fetchHistory(conversation.getId(), null, 3, seekerIdentity);

        assertThat(history.messages()).hasSize(3);
        assertThat(history.messages().get(0).mine()).isTrue();
        assertThat(history.messages().get(1).mine()).isFalse();
        assertThat(history.meta().hasMore()).isTrue();
        assertThat(history.meta().nextBefore()).isEqualTo(rows.get(2).getId());
    }

    @Test
    void historyPagesFromCursorMessage() {
        Message cursor = message(conversation, owner, Instant.parse("2026-12-21T09:00:00Z"));
        Message older = message(conversation, seeker, Instant.parse("2026-12-21T08:00:00Z"));
        when(messageRepository.findByIdAndConversation_Id(cursor.getId(), conversation.getId())).thenReturn(Optional.of(cursor));
        when(messageRepository.findBefore(conversation.getId(), cursor.getCreatedAt(), cursor.getId(), 31))
                .thenReturn(List.of(older));

        MessageHistory history = service.fetchHistory(conversation.getId(), cursor.getId(), 30, seekerIdentity);

        assertThat(history.messages()).extracting("id").containsExactly(older.getId());
        assertThat(history.meta().hasMore()).isFalse();
        assertThat(history.meta().nextBefore()).isNull();
    }

    @Test
    void historyRejectsCursorFromAnotherConversation() {
        UUID foreignMessage = UUID.randomUUID();
        when(messageRepository.findByIdAndConversation_Id(foreignMessage, conversation.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.fetchHistory(conversation.getId(), foreignMessage, 30, seekerIdentity))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void historyRejectsLimitOutsideRange() {
        assertThatThrownBy(() -> service.fetchHistory(conversation.getId(), null, 0, seekerIdentity))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.fetchHistory(conversation.getId(), null, 101, seekerIdentity))
                .isInstanceOf(BadRequestException.class);
        verify(messageRepository, never()).findLatest(any(), anyInt());
    }

    private static Message message(Conversation conversation, User sender, Instant createdAt) {
        return Message.builder()
                .id(UUID.randomUUID())
                .conversation(conversation)
                .sender(sender)
                .clientMessageId(UUID.randomUUID())
                .body("Hello")
                .createdAt(createdAt)
                .build();
    }
}
