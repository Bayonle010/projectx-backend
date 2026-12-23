package com.project_x.messaging.service.impl;

import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.paginationhelper.CursorPaginationAdapters;
import com.project_x.core.paginationhelper.TimeIdCursor;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.file.entity.MediaAsset;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.messaging.dto.request.MessageReceiptRequest;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.dto.response.MessageAttachmentResponse;
import com.project_x.messaging.dto.response.MessageReceiptResponse;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.event.MessagingEventPublisher;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.messaging.service.MessageAttachmentService;
import com.project_x.messaging.service.MessagePreview;
import com.project_x.messaging.service.MessageService;
import com.project_x.messaging.service.SendMessageResult;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;
    private final MessagingEventPublisher messagingEventPublisher;
    private final MessageAttachmentService attachmentService;
    private final InteractionEventRecorder interactionEventRecorder;

    @Override
    @Transactional
    public SendMessageResult send(
            UUID conversationId,
            SendMessageRequest request,
            AuthenticationIdentity authenticationIdentity
    ) {
        String body = request.body() == null || request.body().isBlank() ? null : request.body().strip();
        boolean hasFiles = request.mediaIds() != null && !request.mediaIds().isEmpty();
        if (body == null && !hasFiles) {
            throw new BadRequestException("A message needs text, at least one file, or both");
        }

        User sender = userService.fetchAuthenticatedUser(authenticationIdentity);
        Conversation conversation = findConversationForParticipant(conversationId, sender.getId());

        Optional<Message> previous = messageRepository.findBySender_IdAndClientMessageId(sender.getId(), request.clientMessageId());
        if (previous.isPresent()) {
            return new SendMessageResult(toRetryResponse(previous.get(), conversation.getId(), sender.getId()), false);
        }

        // Checked after the retry lookup, so a retry still succeeds if a file was since removed.
        List<MediaAsset> files = attachmentService.requireAttachable(sender.getId(), request.mediaIds());

        // Postgres stores microseconds; truncating keeps the history cursor exact.
        Instant sentAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        UUID messageId = UUID.randomUUID();

        int inserted = messageRepository.insertIfAbsent(
                messageId, conversation.getId(), sender.getId(), request.clientMessageId(), body, sentAt);

        if (inserted == 0) {
            // A concurrent retry stored it first.
            Message stored = messageRepository
                    .findBySender_IdAndClientMessageId(sender.getId(), request.clientMessageId())
                    .orElseThrow(() -> new IllegalStateException("Message could not be loaded"));
            return new SendMessageResult(toRetryResponse(stored, conversation.getId(), sender.getId()), false);
        }

        List<MessageAttachmentResponse> attachments = attachmentService.attach(messageId, files);

        conversationRepository.updateLastMessage(
                conversation.getId(), messageId, sender.getId(), MessagePreview.of(body, attachments), sentAt);
        recordFirstContact(conversation, sender.getId(), messageId);

        MessageResponse response = MessageResponse.builder()
                .id(messageId)
                .conversationId(conversation.getId())
                .clientMessageId(request.clientMessageId())
                .senderId(sender.getId())
                .mine(true)
                .body(body)
                .attachments(attachments)
                .status(MessageStatus.SENT)
                .createdAt(sentAt)
                .build();

        // Retries above return early, so each message is pushed once.
        messagingEventPublisher.messageCreated(response);

        return new SendMessageResult(response, true);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPage<MessageResponse> fetchHistory(
            UUID conversationId,
            String cursor,
            Integer requestedLimit,
            AuthenticationIdentity authenticationIdentity
    ) {
        User viewer = userService.fetchAuthenticatedUser(authenticationIdentity);
        Conversation conversation = findConversationForParticipant(conversationId, viewer.getId());

        int limit = CursorPaginationAdapters.resolveLimit(requestedLimit);
        int fetchSize = CursorPaginationAdapters.fetchSize(limit);

        // The query is scoped to this conversation, so a tampered cursor only moves the start point.
        List<Message> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = messageRepository.findLatest(conversation.getId(), fetchSize);
        } else {
            TimeIdCursor position = TimeIdCursor.decode(cursor);
            rows = messageRepository.findBefore(conversation.getId(), position.timestamp(), position.id(), fetchSize);
        }

        Map<UUID, List<MessageAttachmentResponse>> attachments =
                attachmentService.load(rows.stream().map(Message::getId).toList());

        CursorPage<MessageResponse> page = CursorPaginationAdapters.toPage(
                rows,
                limit,
                message -> new TimeIdCursor(message.getCreatedAt(), message.getId()).encode(),
                message -> toResponse(message, conversation.getId(), viewer.getId(),
                        attachments.getOrDefault(message.getId(), List.of()))
        );
        // Rows are read newest first so each page steps back in time; within a
        // page they are returned oldest to newest, the order a chat shows them.
        return new CursorPage<>(page.items().reversed(), page.meta());
    }

    @Override
    @Transactional
    public MessageReceiptResponse markDelivered(
            UUID conversationId,
            MessageReceiptRequest request,
            AuthenticationIdentity authenticationIdentity
    ) {
        return markUpTo(conversationId, request, authenticationIdentity, MessageStatus.DELIVERED);
    }

    @Override
    @Transactional
    public MessageReceiptResponse markRead(
            UUID conversationId,
            MessageReceiptRequest request,
            AuthenticationIdentity authenticationIdentity
    ) {
        return markUpTo(conversationId, request, authenticationIdentity, MessageStatus.READ);
    }

    /**
     * Stamps the other participant's messages up to the given one. Only empty
     * timestamps are filled, so a status never moves backwards and repeating a
     * call changes nothing. A sender can never ack their own messages.
     */
    private MessageReceiptResponse markUpTo(
            UUID conversationId,
            MessageReceiptRequest request,
            AuthenticationIdentity authenticationIdentity,
            MessageStatus status
    ) {
        User viewer = userService.fetchAuthenticatedUser(authenticationIdentity);
        Conversation conversation = findConversationForParticipant(conversationId, viewer.getId());

        Message upTo = messageRepository
                .findByIdAndConversation_Id(request.upToMessageId(), conversation.getId())
                .orElseThrow(() -> new BadRequestException("upToMessageId must be a message in this conversation"));

        Instant at = Instant.now().truncatedTo(ChronoUnit.MICROS);
        int updated = status == MessageStatus.READ
                ? messageRepository.markReadUpTo(conversation.getId(), viewer.getId(), upTo.getCreatedAt(), upTo.getId(), at)
                : messageRepository.markDeliveredUpTo(conversation.getId(), viewer.getId(), upTo.getCreatedAt(), upTo.getId(), at);

        long unreadCount = messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), viewer.getId());

        MessageReceiptResponse receipt = MessageReceiptResponse.builder()
                .conversationId(conversation.getId())
                .upToMessageId(upTo.getId())
                .status(status)
                .at(at)
                .updatedCount(updated)
                .unreadCount(unreadCount)
                .build();

        messagingEventPublisher.receiptsUpdated(conversation, viewer.getId(), receipt);

        return receipt;
    }

    /**
     * Contacting the owner is a strong interest signal, so it counts once per
     * conversation: on the seeker's first message, not on every message.
     * Owner messages never count.
     */
    private void recordFirstContact(Conversation conversation, UUID senderId, UUID messageId) {
        if (!conversation.getSeeker().getId().equals(senderId)
                || messageRepository.existsByConversation_IdAndSender_IdAndIdNot(conversation.getId(), senderId, messageId)) {
            return;
        }
        interactionEventRecorder.record(senderId, conversation.getListing().getId(), InteractionType.CONTACT_OWNER);
    }

    private Conversation findConversationForParticipant(UUID conversationId, UUID userId) {
        return conversationRepository
                .findForParticipant(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    private MessageResponse toRetryResponse(Message message, UUID conversationId, UUID senderId) {
        if (!message.getConversation().getId().equals(conversationId)) {
            throw new ConflictException("clientMessageId was already used for a message in another conversation");
        }
        return toResponse(message, conversationId, senderId, attachmentService.load(message.getId()));
    }

    private static MessageResponse toResponse(
            Message message,
            UUID conversationId,
            UUID viewerId,
            List<MessageAttachmentResponse> attachments
    ) {
        UUID senderId = message.getSender().getId();
        return MessageResponse.builder()
                .id(message.getId())
                .conversationId(conversationId)
                .clientMessageId(message.getClientMessageId())
                .senderId(senderId)
                .mine(senderId.equals(viewerId))
                .body(message.getBody())
                .attachments(attachments)
                .status(message.getStatus())
                .createdAt(message.getCreatedAt())
                .deliveredAt(message.getDeliveredAt())
                .readAt(message.getReadAt())
                .build();
    }
}
