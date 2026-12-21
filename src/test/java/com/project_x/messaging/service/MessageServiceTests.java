package com.project_x.messaging.service;

import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.paginationhelper.TimeIdCursor;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.MessageReceiptRequest;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.dto.response.MessageReceiptResponse;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.event.MessagingEventPublisher;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageServiceTests {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final MessageRepository messageRepository = mock(MessageRepository.class);
    private final UserService userService = mock(UserService.class);
    private final MessagingEventPublisher messagingEventPublisher = mock(MessagingEventPublisher.class);

    private final MessageServiceImpl service = new MessageServiceImpl(
            conversationRepository, messageRepository, userService, messagingEventPublisher);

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
        verify(messagingEventPublisher).messageCreated(result.message());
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
        verify(messagingEventPublisher, never()).messageCreated(any());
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
        verify(messagingEventPublisher, never()).messageCreated(any());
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

        CursorPage<MessageResponse> history = service.fetchHistory(conversation.getId(), null, 3, seekerIdentity);

        assertThat(history.items()).hasSize(3);
        assertThat(history.items().get(0).mine()).isTrue();
        assertThat(history.items().get(1).mine()).isFalse();
        assertThat(history.meta().hasMore()).isTrue();
        TimeIdCursor next = TimeIdCursor.decode(history.meta().nextCursor());
        assertThat(next.id()).isEqualTo(rows.get(2).getId());
        assertThat(next.timestamp()).isEqualTo(rows.get(2).getCreatedAt());
    }

    @Test
    void historyPagesFromCursorToken() {
        Instant cursorTime = Instant.parse("2026-12-21T09:00:00Z");
        UUID cursorId = UUID.randomUUID();
        Message older = message(conversation, seeker, Instant.parse("2026-12-21T08:00:00Z"));
        when(messageRepository.findBefore(conversation.getId(), cursorTime, cursorId, 31)).thenReturn(List.of(older));

        CursorPage<MessageResponse> history = service.fetchHistory(
                conversation.getId(), new TimeIdCursor(cursorTime, cursorId).encode(), 30, seekerIdentity);

        assertThat(history.items()).extracting("id").containsExactly(older.getId());
        assertThat(history.meta().hasMore()).isFalse();
        assertThat(history.meta().nextCursor()).isNull();
    }

    @Test
    void historyRejectsMalformedCursor() {
        assertThatThrownBy(() -> service.fetchHistory(conversation.getId(), "not-a-cursor", 30, seekerIdentity))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void historyCapsOversizedLimit() {
        when(messageRepository.findLatest(conversation.getId(), 101)).thenReturn(List.of());

        CursorPage<MessageResponse> history = service.fetchHistory(conversation.getId(), null, 500, seekerIdentity);

        assertThat(history.meta().limit()).isEqualTo(100);
        verify(messageRepository).findLatest(conversation.getId(), 101);
    }

    @Test
    void markReadStampsOtherPersonsMessagesUpToTheGivenOne() {
        Message upTo = message(conversation, owner, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findByIdAndConversation_Id(upTo.getId(), conversation.getId())).thenReturn(Optional.of(upTo));
        when(messageRepository.markReadUpTo(eq(conversation.getId()), eq(seeker.getId()), eq(upTo.getCreatedAt()), eq(upTo.getId()), any()))
                .thenReturn(15);
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), seeker.getId()))
                .thenReturn(0L);

        MessageReceiptResponse response = service.markRead(
                conversation.getId(), new MessageReceiptRequest(upTo.getId()), seekerIdentity);

        assertThat(response.status()).isEqualTo(MessageStatus.READ);
        assertThat(response.updatedCount()).isEqualTo(15);
        assertThat(response.unreadCount()).isZero();
        assertThat(response.upToMessageId()).isEqualTo(upTo.getId());
        verify(messageRepository, never()).markDeliveredUpTo(any(), any(), any(), any(), any());
        verify(messagingEventPublisher).receiptsUpdated(conversation, seeker.getId(), response);
    }

    @Test
    void markDeliveredUsesDeliveredUpdate() {
        Message upTo = message(conversation, owner, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findByIdAndConversation_Id(upTo.getId(), conversation.getId())).thenReturn(Optional.of(upTo));
        when(messageRepository.markDeliveredUpTo(any(), any(), any(), any(), any())).thenReturn(2);
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), seeker.getId()))
                .thenReturn(2L);

        MessageReceiptResponse response = service.markDelivered(
                conversation.getId(), new MessageReceiptRequest(upTo.getId()), seekerIdentity);

        assertThat(response.status()).isEqualTo(MessageStatus.DELIVERED);
        assertThat(response.unreadCount()).isEqualTo(2);
        verify(messageRepository).markDeliveredUpTo(
                eq(conversation.getId()), eq(seeker.getId()), eq(upTo.getCreatedAt()), eq(upTo.getId()), any());
        verify(messageRepository, never()).markReadUpTo(any(), any(), any(), any(), any());
        verify(messagingEventPublisher).receiptsUpdated(conversation, seeker.getId(), response);
    }

    @Test
    void receiptRejectsMessageFromAnotherConversation() {
        UUID foreignMessage = UUID.randomUUID();
        when(messageRepository.findByIdAndConversation_Id(foreignMessage, conversation.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(conversation.getId(), new MessageReceiptRequest(foreignMessage), seekerIdentity))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void nonParticipantCannotSendReceipts() {
        UUID unknownConversation = UUID.randomUUID();
        when(conversationRepository.findForParticipant(unknownConversation, seeker.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markDelivered(unknownConversation, new MessageReceiptRequest(UUID.randomUUID()), seekerIdentity))
                .isInstanceOf(ResourceNotFoundException.class);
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
