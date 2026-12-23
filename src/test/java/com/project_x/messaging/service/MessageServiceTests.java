package com.project_x.messaging.service;

import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.paginationhelper.TimeIdCursor;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.file.MediaKind;
import com.project_x.file.entity.MediaAsset;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.listing.entity.Listing;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;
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
import java.util.Map;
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
    private final MessageAttachmentService attachmentService = mock(MessageAttachmentService.class);
    private final InteractionEventRecorder interactionEventRecorder = mock(InteractionEventRecorder.class);

    private final MessageServiceImpl service = new MessageServiceImpl(
            conversationRepository, messageRepository, userService, messagingEventPublisher, attachmentService,
            interactionEventRecorder);

    private final User seeker = User.builder().id(UUID.randomUUID()).firstname("Ada").lastname("Seeker").build();
    private final User owner = User.builder().id(UUID.randomUUID()).firstname("Tunde").lastname("Owner").build();
    private final AuthenticationIdentity seekerIdentity = AuthenticationIdentity.builder().id(seeker.getId().toString()).build();
    private final Listing listing = Listing.builder().id(UUID.randomUUID()).build();
    private final Conversation conversation = Conversation.builder().id(UUID.randomUUID()).listing(listing).seeker(seeker).owner(owner).build();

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
                new SendMessageRequest(clientMessageId, "  Hello, when can I\n come for an inspection?  ", List.of()),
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
    void firstSeekerMessageRecordsContactOwner() {
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);

        service.send(conversation.getId(), new SendMessageRequest(UUID.randomUUID(), "Hello", List.of()), seekerIdentity);

        verify(interactionEventRecorder).record(seeker.getId(), listing.getId(), InteractionType.CONTACT_OWNER);
    }

    @Test
    void laterSeekerMessagesDoNotRecordContactOwnerAgain() {
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(messageRepository.existsByConversation_IdAndSender_IdAndIdNot(eq(conversation.getId()), eq(seeker.getId()), any()))
                .thenReturn(true);

        service.send(conversation.getId(), new SendMessageRequest(UUID.randomUUID(), "Any update?", List.of()), seekerIdentity);

        verify(interactionEventRecorder, never()).record(any(), any(), any());
    }

    @Test
    void ownerReplyDoesNotRecordContactOwner() {
        AuthenticationIdentity ownerIdentity = AuthenticationIdentity.builder().id(owner.getId().toString()).build();
        when(userService.fetchAuthenticatedUser(ownerIdentity)).thenReturn(owner);
        when(conversationRepository.findForParticipant(conversation.getId(), owner.getId())).thenReturn(Optional.of(conversation));
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);

        service.send(conversation.getId(), new SendMessageRequest(UUID.randomUUID(), "Yes, it is available", List.of()), ownerIdentity);

        verify(interactionEventRecorder, never()).record(any(), any(), any());
    }

    @Test
    void retryReturnsSavedMessageWithoutSavingAgain() {
        Message saved = message(conversation, seeker, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.of(saved));

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello", List.of()), seekerIdentity);

        assertThat(result.created()).isFalse();
        assertThat(result.message().id()).isEqualTo(saved.getId());
        verify(messageRepository, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
        verify(conversationRepository, never()).updateLastMessage(any(), any(), any(), any(), any());
        verify(messagingEventPublisher, never()).messageCreated(any());
        verify(interactionEventRecorder, never()).record(any(), any(), any());
    }

    @Test
    void concurrentRetryReturnsTheMessageThatWonTheInsert() {
        Message saved = message(conversation, seeker, Instant.parse("2026-12-21T09:00:00Z"));
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.empty(), Optional.of(saved));
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(0);

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello", List.of()), seekerIdentity);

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
                conversation.getId(), new SendMessageRequest(saved.getClientMessageId(), "Hello", List.of()), seekerIdentity))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void nonParticipantCannotSend() {
        UUID unknownConversation = UUID.randomUUID();
        when(conversationRepository.findForParticipant(unknownConversation, seeker.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.send(
                unknownConversation, new SendMessageRequest(UUID.randomUUID(), "Hello", List.of()), seekerIdentity))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void emptyMessageIsRejectedBeforeAnyLookup() {
        assertThatThrownBy(() -> service.send(
                conversation.getId(), new SendMessageRequest(UUID.randomUUID(), "   ", List.of()), seekerIdentity))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("text, at least one file, or both");
        assertThatThrownBy(() -> service.send(
                conversation.getId(), new SendMessageRequest(UUID.randomUUID(), null, null), seekerIdentity))
                .isInstanceOf(BadRequestException.class);
        verify(messageRepository, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
    }

    @Test
    void filesOnlyMessageIsSavedWithItsFilesInOrder() {
        UUID clientMessageId = UUID.randomUUID();
        MediaAsset first = image();
        MediaAsset second = image();
        List<UUID> mediaIds = List.of(first.getId(), second.getId());
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), clientMessageId)).thenReturn(Optional.empty());
        when(attachmentService.requireAttachable(seeker.getId(), mediaIds)).thenReturn(List.of(first, second));
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(attachmentService.attach(any(), eq(List.of(first, second)))).thenReturn(List.of(file(first), file(second)));

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(clientMessageId, null, mediaIds), seekerIdentity);

        assertThat(result.message().body()).isNull();
        assertThat(result.message().attachments()).extracting(MessageAttachmentResponse::mediaId)
                .containsExactly(first.getId(), second.getId());
        verify(messageRepository).insertIfAbsent(eq(result.message().id()), eq(conversation.getId()), eq(seeker.getId()),
                eq(clientMessageId), eq(null), any());
        verify(attachmentService).attach(result.message().id(), List.of(first, second));
        verify(conversationRepository).updateLastMessage(
                eq(conversation.getId()), eq(result.message().id()), eq(seeker.getId()), eq("2 photos"), any());
    }

    @Test
    void textWithFilesUsesTheTextAsPreview() {
        UUID clientMessageId = UUID.randomUUID();
        MediaAsset photo = image();
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), clientMessageId)).thenReturn(Optional.empty());
        when(attachmentService.requireAttachable(seeker.getId(), List.of(photo.getId()))).thenReturn(List.of(photo));
        when(messageRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);
        when(attachmentService.attach(any(), eq(List.of(photo)))).thenReturn(List.of(file(photo)));

        SendMessageResult result = service.send(
                conversation.getId(), new SendMessageRequest(clientMessageId, "The kitchen", List.of(photo.getId())), seekerIdentity);

        assertThat(result.message().body()).isEqualTo("The kitchen");
        assertThat(result.message().attachments()).hasSize(1);
        verify(conversationRepository).updateLastMessage(any(), any(), any(), eq("The kitchen"), any());
    }

    @Test
    void retryReturnsTheSavedFilesWithoutCheckingThemAgain() {
        Message saved = message(conversation, seeker, Instant.parse("2026-12-21T09:00:00Z"));
        MessageAttachmentResponse file = file(image());
        when(messageRepository.findBySender_IdAndClientMessageId(seeker.getId(), saved.getClientMessageId()))
                .thenReturn(Optional.of(saved));
        when(attachmentService.load(saved.getId())).thenReturn(List.of(file));

        SendMessageResult result = service.send(conversation.getId(),
                new SendMessageRequest(saved.getClientMessageId(), null, List.of(file.mediaId())), seekerIdentity);

        assertThat(result.created()).isFalse();
        assertThat(result.message().attachments()).containsExactly(file);
        verify(attachmentService, never()).requireAttachable(any(), any());
    }

    @Test
    void historyListsPageOldestFirstWithEachMessagesFiles() {
        Message withFile = message(conversation, owner, Instant.parse("2026-12-21T09:00:00Z"));
        Message textOnly = message(conversation, seeker, Instant.parse("2026-12-21T08:59:00Z"));
        MessageAttachmentResponse file = file(image());
        when(messageRepository.findLatest(conversation.getId(), 31)).thenReturn(List.of(withFile, textOnly));
        when(attachmentService.load(List.of(withFile.getId(), textOnly.getId())))
                .thenReturn(Map.of(withFile.getId(), List.of(file)));

        CursorPage<MessageResponse> history = service.fetchHistory(conversation.getId(), null, null, seekerIdentity);

        assertThat(history.items()).extracting("id").containsExactly(textOnly.getId(), withFile.getId());
        assertThat(history.items().get(0).attachments()).isEmpty();
        assertThat(history.items().get(1).attachments()).containsExactly(file);
    }

    @Test
    void historyReportsOlderPageUsingExtraRow() {
        List<Message> rows = IntStream.range(0, 4)
                .mapToObj(index -> message(conversation, index % 2 == 0 ? seeker : owner,
                        Instant.parse("2026-12-21T09:00:00Z").minusSeconds(index)))
                .toList();
        when(messageRepository.findLatest(conversation.getId(), 4)).thenReturn(rows);

        CursorPage<MessageResponse> history = service.fetchHistory(conversation.getId(), null, 3, seekerIdentity);

        assertThat(history.items()).extracting("id")
                .containsExactly(rows.get(2).getId(), rows.get(1).getId(), rows.get(0).getId());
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

    private static MessageAttachmentResponse file(MediaAsset asset) {
        return MessageAttachmentResponse.builder().mediaId(asset.getId()).kind(asset.getKind()).build();
    }

    private static MediaAsset image() {
        MediaAsset asset = new MediaAsset();
        asset.setId(UUID.randomUUID());
        asset.setKind(MediaKind.IMAGE);
        asset.setOriginalUrl("https://res.cloudinary.com/test/image/upload/" + asset.getId() + ".jpg");
        return asset;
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
