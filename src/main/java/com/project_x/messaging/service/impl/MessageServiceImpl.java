package com.project_x.messaging.service.impl;

import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.paginationhelper.CursorPaginationAdapters;
import com.project_x.core.paginationhelper.TimeIdCursor;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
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
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;

    @Override
    @Transactional
    public SendMessageResult send(
            UUID conversationId,
            SendMessageRequest request,
            AuthenticationIdentity authenticationIdentity
    ) {
        User sender = userService.fetchAuthenticatedUser(authenticationIdentity);
        Conversation conversation = findConversationForParticipant(conversationId, sender.getId());

        Optional<Message> previous = messageRepository.findBySender_IdAndClientMessageId(sender.getId(), request.clientMessageId());
        if (previous.isPresent()) {
            return new SendMessageResult(toRetryResponse(previous.get(), conversation.getId(), sender.getId()), false);
        }

        String body = request.body().strip();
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

        conversationRepository.updateLastMessage(conversation.getId(), messageId, sender.getId(), MessagePreview.of(body), sentAt);

        MessageResponse response = MessageResponse.builder()
                .id(messageId)
                .conversationId(conversation.getId())
                .clientMessageId(request.clientMessageId())
                .senderId(sender.getId())
                .mine(true)
                .body(body)
                .status(MessageStatus.SENT)
                .createdAt(sentAt)
                .build();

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

        return CursorPaginationAdapters.toPage(
                rows,
                limit,
                message -> new TimeIdCursor(message.getCreatedAt(), message.getId()).encode(),
                message -> toResponse(message, conversation.getId(), viewer.getId())
        );
    }

    private Conversation findConversationForParticipant(UUID conversationId, UUID userId) {
        return conversationRepository
                .findForParticipant(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
    }

    private static MessageResponse toRetryResponse(Message message, UUID conversationId, UUID senderId) {
        if (!message.getConversation().getId().equals(conversationId)) {
            throw new ConflictException("clientMessageId was already used for a message in another conversation");
        }
        return toResponse(message, conversationId, senderId);
    }

    private static MessageResponse toResponse(Message message, UUID conversationId, UUID viewerId) {
        UUID senderId = message.getSender().getId();
        return MessageResponse.builder()
                .id(message.getId())
                .conversationId(conversationId)
                .clientMessageId(message.getClientMessageId())
                .senderId(senderId)
                .mine(senderId.equals(viewerId))
                .body(message.getBody())
                .status(message.getStatus())
                .createdAt(message.getCreatedAt())
                .deliveredAt(message.getDeliveredAt())
                .readAt(message.getReadAt())
                .build();
    }
}
