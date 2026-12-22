package com.project_x.messaging.reminder;

import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.messaging.service.MessageAttachmentService;
import com.project_x.messaging.service.MessagePreview;
import com.project_x.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

/**
 * Decides whether a due reminder becomes an email. One reminder costs a few
 * small queries, and only when a message was sent 15 minutes earlier.
 */
@Service
@RequiredArgsConstructor
public class MessageReminderService {

    /** A recipient gets at most one reminder per conversation in this window. */
    static final Duration EMAIL_INTERVAL = Duration.ofHours(1);

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final MessageAttachmentService attachmentService;

    /**
     * Returns the email to send when the message is still unread and the
     * recipient was not emailed about this conversation in the last hour, and
     * records the email as sent. Empty means send nothing.
     */
    @Transactional
    public Optional<MessageReminderEmail> claim(UUID messageId) {
        Optional<Message> found = messageRepository.findForReminder(messageId);
        if (found.isEmpty() || found.get().getReadAt() != null) {
            return Optional.empty();
        }

        Message message = found.get();
        Conversation conversation = message.getConversation();
        User sender = message.getSender();
        boolean recipientIsOwner = conversation.getSeeker().getId().equals(sender.getId());
        User recipient = recipientIsOwner ? conversation.getOwner() : conversation.getSeeker();
        if (recipient.getEmail() == null || recipient.getEmail().isBlank()) {
            return Optional.empty();
        }

        // Postgres keeps microseconds; matching precision lets release() find this exact claim.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        Instant cutoff = now.minus(EMAIL_INTERVAL);
        int claimed = recipientIsOwner
                ? conversationRepository.claimOwnerReminder(conversation.getId(), now, cutoff)
                : conversationRepository.claimSeekerReminder(conversation.getId(), now, cutoff);
        if (claimed == 0) {
            return Optional.empty();
        }

        long unreadCount = messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(
                conversation.getId(), recipient.getId());

        return Optional.of(new MessageReminderEmail(
                conversation.getId(),
                now,
                recipient.getEmail(),
                recipient.getFirstname(),
                sender.getFirstname(),
                conversation.getListingAddressSnapshot(),
                MessagePreview.of(message.getBody(), attachmentService.load(message.getId())),
                unreadCount
        ));
    }

    /** Called when the email failed, so a later attempt is allowed to send it. */
    @Transactional
    public void release(MessageReminderEmail email) {
        conversationRepository.releaseReminder(email.conversationId(), email.claimedAt());
    }
}
