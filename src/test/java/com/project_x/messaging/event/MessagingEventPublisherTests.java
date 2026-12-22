package com.project_x.messaging.event;

import com.project_x.listing.entity.Listing;
import com.project_x.listing.enums.ListingRelationshipType;
import com.project_x.messaging.dto.event.NewMessageEvent;
import com.project_x.messaging.dto.event.ReceiptEvent;
import com.project_x.messaging.dto.event.UnreadChangedEvent;
import com.project_x.messaging.dto.response.MessageReceiptResponse;
import com.project_x.messaging.dto.response.MessageResponse;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.enums.ConversationParticipantRole;
import com.project_x.messaging.enums.MessageStatus;
import com.project_x.messaging.projection.UnreadSummaryProjection;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.user.entity.User;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessagingEventPublisherTests {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final MessageRepository messageRepository = mock(MessageRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private final MessagingEventPublisher publisher =
            new MessagingEventPublisher(conversationRepository, messageRepository, eventPublisher);

    private final User seeker = User.builder().id(UUID.randomUUID()).firstname("Ada").lastname("Seeker").build();
    private final User owner = User.builder().id(UUID.randomUUID()).firstname("Tunde").lastname("Agent").build();
    private final Listing listing = Listing.builder()
            .id(UUID.randomUUID())
            .relationshipType(ListingRelationshipType.AGENT)
            .build();
    private final Conversation conversation = Conversation.builder()
            .id(UUID.randomUUID())
            .listing(listing)
            .seeker(seeker)
            .owner(owner)
            .build();

    @Test
    void newMessageGoesToBothParticipantsFromTheirOwnPointOfView() {
        MessageResponse sent = MessageResponse.builder()
                .id(UUID.randomUUID())
                .conversationId(conversation.getId())
                .clientMessageId(UUID.randomUUID())
                .senderId(seeker.getId())
                .mine(true)
                .body("Is it still available?")
                .status(MessageStatus.SENT)
                .createdAt(Instant.parse("2026-12-21T09:00:00Z"))
                .build();
        when(conversationRepository.findForParticipant(conversation.getId(), seeker.getId())).thenReturn(Optional.of(conversation));
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), owner.getId())).thenReturn(3L);
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), seeker.getId())).thenReturn(0L);
        when(conversationRepository.summariseUnread(owner.getId())).thenReturn(summary(7L, 2L));
        when(conversationRepository.summariseUnread(seeker.getId())).thenReturn(null);

        publisher.messageCreated(sent);

        MessagingPushEvent event = capturePushEvent();
        assertThat(event.pushes()).hasSize(2);

        MessagingPush toOwner = event.pushes().get(0);
        assertThat(toOwner.userId()).isEqualTo(owner.getId());
        assertThat(toOwner.destination()).isEqualTo(MessagingDestinations.MESSAGES);
        NewMessageEvent ownerPayload = (NewMessageEvent) toOwner.payload();
        assertThat(ownerPayload.message().mine()).isFalse();
        assertThat(ownerPayload.message().id()).isEqualTo(sent.id());
        assertThat(ownerPayload.conversation().unreadCount()).isEqualTo(3);
        assertThat(ownerPayload.conversation().myRole()).isEqualTo(ConversationParticipantRole.AGENT);
        assertThat(ownerPayload.conversation().counterpart().id()).isEqualTo(seeker.getId());
        assertThat(ownerPayload.totalUnread()).isEqualTo(new UnreadSummaryResponse(7, 2));

        assertThat(captureEvents()).contains(new MessageSentEvent(sent.id()));

        MessagingPush toSeeker = event.pushes().get(1);
        assertThat(toSeeker.userId()).isEqualTo(seeker.getId());
        NewMessageEvent seekerPayload = (NewMessageEvent) toSeeker.payload();
        assertThat(seekerPayload.message().mine()).isTrue();
        assertThat(seekerPayload.conversation().counterpart().id()).isEqualTo(owner.getId());
        assertThat(seekerPayload.totalUnread()).isEqualTo(new UnreadSummaryResponse(0, 0));
    }

    @Test
    void readReceiptNotifiesSenderAndSyncsReadersBadges() {
        MessageReceiptResponse receipt = receipt(MessageStatus.READ, 4, 0);
        when(conversationRepository.summariseUnread(owner.getId())).thenReturn(summary(1L, 1L));

        publisher.receiptsUpdated(conversation, owner.getId(), receipt);

        MessagingPushEvent event = capturePushEvent();
        assertThat(event.pushes()).hasSize(2);

        MessagingPush toSeeker = event.pushes().get(0);
        assertThat(toSeeker.userId()).isEqualTo(seeker.getId());
        assertThat(toSeeker.destination()).isEqualTo(MessagingDestinations.RECEIPTS);
        assertThat(toSeeker.payload()).isEqualTo(
                new ReceiptEvent(conversation.getId(), receipt.upToMessageId(), MessageStatus.READ, receipt.at()));

        MessagingPush toOwner = event.pushes().get(1);
        assertThat(toOwner.userId()).isEqualTo(owner.getId());
        assertThat(toOwner.destination()).isEqualTo(MessagingDestinations.UNREAD);
        assertThat(toOwner.payload()).isEqualTo(
                new UnreadChangedEvent(conversation.getId(), 0, new UnreadSummaryResponse(1, 1)));
    }

    @Test
    void deliveredReceiptOnlyNotifiesSender() {
        publisher.receiptsUpdated(conversation, owner.getId(), receipt(MessageStatus.DELIVERED, 2, 2));

        MessagingPushEvent event = capturePushEvent();
        assertThat(event.pushes()).singleElement()
                .satisfies(push -> {
                    assertThat(push.userId()).isEqualTo(seeker.getId());
                    assertThat(push.destination()).isEqualTo(MessagingDestinations.RECEIPTS);
                });
        verify(conversationRepository, never()).summariseUnread(any());
    }

    @Test
    void receiptThatChangedNothingPushesNothing() {
        publisher.receiptsUpdated(conversation, owner.getId(), receipt(MessageStatus.READ, 0, 0));

        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    private MessagingPushEvent capturePushEvent() {
        return captureEvents().stream()
                .filter(MessagingPushEvent.class::isInstance)
                .map(MessagingPushEvent.class::cast)
                .reduce((first, second) -> {
                    throw new AssertionError("Expected one push event");
                })
                .orElseThrow();
    }

    private java.util.List<Object> captureEvents() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.atLeastOnce()).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    private MessageReceiptResponse receipt(MessageStatus status, int updated, long unread) {
        return MessageReceiptResponse.builder()
                .conversationId(conversation.getId())
                .upToMessageId(UUID.randomUUID())
                .status(status)
                .at(Instant.parse("2026-12-21T09:05:00Z"))
                .updatedCount(updated)
                .unreadCount(unread)
                .build();
    }

    private static UnreadSummaryProjection summary(Long messages, Long conversations) {
        return new UnreadSummaryProjection() {
            @Override
            public Long getUnreadMessages() {
                return messages;
            }

            @Override
            public Long getUnreadConversations() {
                return conversations;
            }
        };
    }
}
