package com.project_x.messaging.event;

import com.project_x.messaging.dto.event.NewMessageEvent;
import com.project_x.messaging.dto.event.ReceiptEvent;
import com.project_x.messaging.dto.event.UnreadChangedEvent;
import com.project_x.messaging.dto.response.MessageReceiptResponse;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.mapper.ConversationMapper;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Builds the socket payloads for messaging changes. Call it inside the
 * transaction that made the change: counts are read there, and the pushes go
 * out only after it commits.
 */
@Component
@RequiredArgsConstructor
public class MessagingEventPublisher {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Tells both participants about a new message and schedules its unread
     * reminder. Expects the message and the conversation's last-message
     * fields to be saved already.
     *
     * @param message the message as the sender sees it
     */
    public void messageCreated(MessageResponse message) {
        UUID senderId = message.senderId();
        Conversation conversation = conversationRepository
                .findForParticipant(message.conversationId(), senderId)
                .orElseThrow(() -> new IllegalStateException("Conversation could not be loaded"));
        UUID recipientId = otherParticipant(conversation, senderId);

        MessageResponse recipientView = message.toBuilder().mine(false).build();

        eventPublisher.publishEvent(new MessagingPushEvent(List.of(
                new MessagingPush(recipientId, MessagingDestinations.MESSAGES, newMessageFor(conversation, recipientView, recipientId)),
                new MessagingPush(senderId, MessagingDestinations.MESSAGES, newMessageFor(conversation, message, senderId))
        )));
        // Starts the 15-minute unread email reminder once the send commits.
        eventPublisher.publishEvent(new MessageSentEvent(message.id()));
    }

    /**
     * Tells the sender their messages were delivered or read, and on read
     * updates the reader's badges on their other devices. Nothing is pushed
     * when the call changed no message.
     *
     * @param actorId the participant who acknowledged the messages
     */
    public void receiptsUpdated(Conversation conversation, UUID actorId, MessageReceiptResponse receipt) {
        if (receipt.updatedCount() == 0) {
            return;
        }

        List<MessagingPush> pushes = new ArrayList<>();
        pushes.add(new MessagingPush(
                otherParticipant(conversation, actorId),
                MessagingDestinations.RECEIPTS,
                new ReceiptEvent(receipt.conversationId(), receipt.upToMessageId(), receipt.status(), receipt.at())
        ));

        if (receipt.status() == MessageStatus.READ) {
            pushes.add(new MessagingPush(
                    actorId,
                    MessagingDestinations.UNREAD,
                    new UnreadChangedEvent(receipt.conversationId(), receipt.unreadCount(), totalUnread(actorId))
            ));
        }

        eventPublisher.publishEvent(new MessagingPushEvent(pushes));
    }

    private NewMessageEvent newMessageFor(Conversation conversation, MessageResponse message, UUID receiverId) {
        long unreadCount = messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), receiverId);
        return new NewMessageEvent(
                message,
                ConversationMapper.toResponse(conversation, receiverId, unreadCount),
                totalUnread(receiverId)
        );
    }

    private UnreadSummaryResponse totalUnread(UUID userId) {
        return UnreadSummaryResponse.from(conversationRepository.summariseUnread(userId));
    }

    private static UUID otherParticipant(Conversation conversation, UUID userId) {
        UUID seekerId = conversation.getSeeker().getId();
        return seekerId.equals(userId) ? conversation.getOwner().getId() : seekerId;
    }
}
