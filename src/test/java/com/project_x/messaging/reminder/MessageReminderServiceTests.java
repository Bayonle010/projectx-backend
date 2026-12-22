package com.project_x.messaging.reminder;

import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.entity.Message;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.messaging.service.MessageAttachmentService;
import com.project_x.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessageReminderServiceTests {

    private final MessageRepository messageRepository = mock(MessageRepository.class);
    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final MessageAttachmentService attachmentService = mock(MessageAttachmentService.class);
    private final MessageReminderService service =
            new MessageReminderService(messageRepository, conversationRepository, attachmentService);

    private final User seeker = User.builder().id(UUID.randomUUID()).firstname("Ada").email("ada@example.com").build();
    private final User owner = User.builder().id(UUID.randomUUID()).firstname("Tunde").email("tunde@example.com").build();
    private final Conversation conversation = Conversation.builder()
            .id(UUID.randomUUID())
            .seeker(seeker)
            .owner(owner)
            .listingAddressSnapshot("Herbert Macaulay Way, Yaba, Lagos")
            .build();

    @Test
    void unreadMessageFromSeekerEmailsTheOwner() {
        Message message = message(seeker, null);
        when(messageRepository.findForReminder(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.claimOwnerReminder(eq(conversation.getId()), any(), any())).thenReturn(1);
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), owner.getId()))
                .thenReturn(3L);
        when(attachmentService.load(message.getId())).thenReturn(List.of());

        MessageReminderEmail email = service.claim(message.getId()).orElseThrow();

        assertThat(email.recipientEmail()).isEqualTo("tunde@example.com");
        assertThat(email.recipientFirstName()).isEqualTo("Tunde");
        assertThat(email.senderFirstName()).isEqualTo("Ada");
        assertThat(email.listingAddress()).isEqualTo("Herbert Macaulay Way, Yaba, Lagos");
        assertThat(email.preview()).isEqualTo("Is the flat still available?");
        assertThat(email.unreadCount()).isEqualTo(3);
        verify(conversationRepository, never()).claimSeekerReminder(any(), any(), any());
    }

    @Test
    void claimAllowsOneEmailPerHour() {
        Message message = message(seeker, null);
        when(messageRepository.findForReminder(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.claimOwnerReminder(eq(conversation.getId()), any(), any())).thenReturn(1);

        service.claim(message.getId());

        ArgumentCaptor<Instant> now = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(conversationRepository).claimOwnerReminder(eq(conversation.getId()), now.capture(), cutoff.capture());
        assertThat(Duration.between(cutoff.getValue(), now.getValue())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void unreadMessageFromOwnerEmailsTheSeeker() {
        Message message = message(owner, null);
        when(messageRepository.findForReminder(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.claimSeekerReminder(eq(conversation.getId()), any(), any())).thenReturn(1);

        assertThat(service.claim(message.getId())).get()
                .extracting(MessageReminderEmail::recipientEmail).isEqualTo("ada@example.com");
    }

    @Test
    void readMessageSendsNothing() {
        Message message = message(seeker, Instant.now());
        when(messageRepository.findForReminder(message.getId())).thenReturn(Optional.of(message));

        assertThat(service.claim(message.getId())).isEmpty();
        verify(conversationRepository, never()).claimOwnerReminder(any(), any(), any());
    }

    @Test
    void recentlyEmailedRecipientIsNotEmailedAgain() {
        Message message = message(seeker, null);
        when(messageRepository.findForReminder(message.getId())).thenReturn(Optional.of(message));
        when(conversationRepository.claimOwnerReminder(eq(conversation.getId()), any(), any())).thenReturn(0);

        assertThat(service.claim(message.getId())).isEmpty();
    }

    @Test
    void deletedMessageSendsNothing() {
        UUID missing = UUID.randomUUID();
        when(messageRepository.findForReminder(missing)).thenReturn(Optional.empty());

        assertThat(service.claim(missing)).isEmpty();
    }

    @Test
    void releaseClearsTheClaim() {
        MessageReminderEmail email = new MessageReminderEmail(conversation.getId(), Instant.parse("2026-12-22T09:15:00Z"),
                "tunde@example.com", "Tunde", "Ada", null, "Hi", 1);

        service.release(email);

        verify(conversationRepository).releaseReminder(conversation.getId(), Instant.parse("2026-12-22T09:15:00Z"));
    }

    private Message message(User sender, Instant readAt) {
        return Message.builder()
                .id(UUID.randomUUID())
                .conversation(conversation)
                .sender(sender)
                .body("Is the flat still available?")
                .createdAt(Instant.now().minusSeconds(900))
                .readAt(readAt)
                .build();
    }
}
