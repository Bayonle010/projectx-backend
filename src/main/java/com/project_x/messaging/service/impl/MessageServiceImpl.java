package com.project_x.messaging.service.impl;

import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ConflictException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.messaging.dto.request.SendMessageRequest;
import com.project_x.messaging.dto.response.MessageHistoryMeta;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.messaging.service.MessageHistory;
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

    public static final int MAX_HISTORY_PAGE_SIZE = 100;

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
    public MessageHistory fetchHistory(
            UUID conversationId,
            UUID before,
            int limit,
            AuthenticationIdentity authenticationIdentity
    ) {
        if (limit < 1 || limit > MAX_HISTORY_PAGE_SIZE) {
            throw new BadRequestException("limit must be between 1 and " + MAX_HISTORY_PAGE_SIZE);
        }

        User viewer = userService.fetchAuthenticatedUser(authenticationIdentity);
        Conversation conversation = findConversationForParticipant(conversationId, viewer.getId());

        // One extra row tells us whether an older page exists.
        int fetchSize = limit + 1;
        List<Message> rows;
        if (before == null) {
            rows = messageRepository.findLatest(conversation.getId(), fetchSize);
        } else {
            Message cursor = messageRepository
                    .findByIdAndConversation_Id(before, conversation.getId())
                    .orElseThrow(() -> new BadRequestException("before must be a message in this conversation"));
            rows = messageRepository.findBefore(conversation.getId(), cursor.getCreatedAt(), cursor.getId(), fetchSize);
        }

        boolean hasMore = rows.size() > limit;
        List<Message> page = hasMore ? rows.subList(0, limit) : rows;
        UUID nextBefore = hasMore ? page.get(page.size() - 1).getId() : null;

        List<MessageResponse> messages = page.stream()
                .map(message -> toResponse(message, conversation.getId(), viewer.getId()))
                .toList();

        return new MessageHistory(messages, new MessageHistoryMeta(hasMore, nextBefore));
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
