package com.project_x.messaging.service;

import com.project_x.adress.entity.Lga;
import com.project_x.adress.entity.State;
import com.project_x.core.exception.BadRequestException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.enums.ListingRelationshipType;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.enums.ConversationParticipantRole;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.repository.MessageRepository;
import com.project_x.core.paginationhelper.CursorPage;
import com.project_x.core.paginationhelper.TimeIdCursor;
import com.project_x.messaging.dto.response.UnreadSummaryResponse;
import com.project_x.messaging.projection.InboxRowProjection;
import com.project_x.messaging.projection.UnreadSummaryProjection;
import java.time.Instant;
import com.project_x.messaging.service.impl.ConversationServiceImpl;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConversationServiceTests {

    private final ConversationRepository conversationRepository = mock(ConversationRepository.class);
    private final ListingRepository listingRepository = mock(ListingRepository.class);
    private final ListingImageRepository listingImageRepository = mock(ListingImageRepository.class);
    private final UserService userService = mock(UserService.class);

    private final MessageRepository messageRepository = mock(MessageRepository.class);

    private final ConversationServiceImpl service = new ConversationServiceImpl(
            conversationRepository, messageRepository, listingRepository, listingImageRepository, userService);

    private final User seeker = user("Ada", "Seeker");
    private final User owner = user("Tunde", "Agent");
    private final AuthenticationIdentity seekerIdentity = identity(seeker);
    private final AuthenticationIdentity ownerIdentity = identity(owner);

    @BeforeEach
    void stubUsers() {
        when(userService.fetchAuthenticatedUser(seekerIdentity)).thenReturn(seeker);
        when(userService.fetchAuthenticatedUser(ownerIdentity)).thenReturn(owner);
    }

    @Test
    void createsConversationForPublishedListing() {
        Listing listing = listing(ListingRelationshipType.AGENT, true);
        Conversation conversation = conversation(listing);
        when(conversationRepository.findByListing_IdAndSeeker_Id(listing.getId(), seeker.getId()))
                .thenReturn(Optional.empty(), Optional.of(conversation));
        when(listingRepository.findByIdAndStatus(listing.getId(), ListingStatus.PUBLISHED))
                .thenReturn(Optional.of(listing));
        when(listingImageRepository.findByListing_IdInAndPosition(anyList(), eq(0)))
                .thenReturn(List.of(cover(listing.getId(), "https://img/cover.jpg")));
        when(conversationRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(1);

        StartConversationResult result = service.start(listing.getId(), seekerIdentity);

        ArgumentCaptor<String> address = ArgumentCaptor.forClass(String.class);
        verify(conversationRepository).insertIfAbsent(
                any(), eq(listing.getId()), eq(seeker.getId()), eq(owner.getId()),
                address.capture(), eq("https://img/cover.jpg"));
        assertThat(address.getValue()).isEqualTo("15 Adewale Street, Oke-Baale, Osogbo, Osun");
        assertThat(result.created()).isTrue();
        assertThat(result.conversation().myRole()).isEqualTo(ConversationParticipantRole.SEEKER);
        assertThat(result.conversation().counterpart().id()).isEqualTo(owner.getId());
        assertThat(result.conversation().counterpart().role()).isEqualTo(ConversationParticipantRole.AGENT);
    }

    @Test
    void returnsExistingConversationWithoutCreatingAnother() {
        Listing listing = listing(ListingRelationshipType.OWNER, true);
        listing.setStatus(ListingStatus.ARCHIVED);
        when(conversationRepository.findByListing_IdAndSeeker_Id(listing.getId(), seeker.getId()))
                .thenReturn(Optional.of(conversation(listing)));

        StartConversationResult result = service.start(listing.getId(), seekerIdentity);

        assertThat(result.created()).isFalse();
        verifyNoInteractions(listingRepository);
        verify(conversationRepository, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
    }

    @Test
    void reportsNotCreatedWhenAConcurrentRequestCreatedItFirst() {
        Listing listing = listing(ListingRelationshipType.OWNER, true);
        when(conversationRepository.findByListing_IdAndSeeker_Id(listing.getId(), seeker.getId()))
                .thenReturn(Optional.empty(), Optional.of(conversation(listing)));
        when(listingRepository.findByIdAndStatus(listing.getId(), ListingStatus.PUBLISHED))
                .thenReturn(Optional.of(listing));
        when(conversationRepository.insertIfAbsent(any(), any(), any(), any(), any(), any())).thenReturn(0);

        StartConversationResult result = service.start(listing.getId(), seekerIdentity);

        assertThat(result.created()).isFalse();
    }

    @Test
    void rejectsListingThatIsNotPublished() {
        UUID listingId = UUID.randomUUID();
        when(conversationRepository.findByListing_IdAndSeeker_Id(listingId, seeker.getId())).thenReturn(Optional.empty());
        when(listingRepository.findByIdAndStatus(listingId, ListingStatus.PUBLISHED)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.start(listingId, seekerIdentity))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsConversationAboutYourOwnListing() {
        Listing listing = listing(ListingRelationshipType.OWNER, true);
        when(conversationRepository.findByListing_IdAndSeeker_Id(listing.getId(), owner.getId())).thenReturn(Optional.empty());
        when(listingRepository.findByIdAndStatus(listing.getId(), ListingStatus.PUBLISHED)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.start(listing.getId(), ownerIdentity))
                .isInstanceOf(BadRequestException.class);
        verify(conversationRepository, never()).insertIfAbsent(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ownerSeesSeekerAsCounterpart() {
        Listing listing = listing(ListingRelationshipType.OWNER, true);
        Conversation conversation = conversation(listing);
        when(conversationRepository.findForParticipant(conversation.getId(), owner.getId()))
                .thenReturn(Optional.of(conversation));
        when(messageRepository.countByConversation_IdAndSender_IdNotAndReadAtIsNull(conversation.getId(), owner.getId()))
                .thenReturn(3L);

        ConversationResponse response = service.fetch(conversation.getId(), ownerIdentity);

        assertThat(response.unreadCount()).isEqualTo(3);

        assertThat(response.myRole()).isEqualTo(ConversationParticipantRole.OWNER);
        assertThat(response.counterpart().id()).isEqualTo(seeker.getId());
        assertThat(response.counterpart().role()).isEqualTo(ConversationParticipantRole.SEEKER);
    }

    @Test
    void nonParticipantGetsNotFound() {
        UUID conversationId = UUID.randomUUID();
        when(conversationRepository.findForParticipant(conversationId, seeker.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.fetch(conversationId, seekerIdentity))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Conversation not found");
    }

    @Test
    void addressLeavesOutStreetWhenOwnerDoesNotShareIt() {
        Listing listing = listing(ListingRelationshipType.OWNER, false);

        assertThat(ConversationServiceImpl.buildSeekerVisibleAddress(listing))
                .isEqualTo("Oke-Baale, Osogbo, Osun");
    }

    @Test
    void inboxKeepsQueryOrderAndReportsNextCursor() {
        Listing listing = listing(ListingRelationshipType.OWNER, true);
        Conversation newest = withLastMessage(conversation(listing), Instant.parse("2026-12-21T10:00:00Z"));
        Conversation middle = withLastMessage(conversation(listing), Instant.parse("2026-12-21T09:00:00Z"));
        Conversation oldest = withLastMessage(conversation(listing), Instant.parse("2026-12-21T08:00:00Z"));
        when(conversationRepository.findInboxPage(eq(seeker.getId()), any(), any(), eq(""), eq(3)))
                .thenReturn(List.of(row(newest, 2), row(middle, 0), row(oldest, 5)));
        when(conversationRepository.findByIdIn(anyList())).thenReturn(List.of(oldest, newest, middle));

        CursorPage<ConversationResponse> inbox = service.fetchInbox(null, 2, null, seekerIdentity);

        assertThat(inbox.items()).extracting(ConversationResponse::id).containsExactly(newest.getId(), middle.getId());
        assertThat(inbox.items()).extracting(ConversationResponse::unreadCount).containsExactly(2L, 0L);
        assertThat(inbox.meta().hasMore()).isTrue();
        assertThat(TimeIdCursor.decode(inbox.meta().nextCursor()))
                .isEqualTo(new TimeIdCursor(middle.getLastMessageAt(), middle.getId()));
        verify(conversationRepository).findInboxPage(
                eq(seeker.getId()), eq(Instant.parse("9999-12-31T23:59:59Z")),
                eq(UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff")), eq(""), eq(3));
    }

    @Test
    void inboxContinuesFromCursorWithSearch() {
        TimeIdCursor cursor = new TimeIdCursor(Instant.parse("2026-12-21T09:00:00Z"), UUID.randomUUID());
        when(conversationRepository.findInboxPage(any(), any(), any(), any(), anyInt())).thenReturn(List.of());
        when(conversationRepository.findByIdIn(anyList())).thenReturn(List.of());

        CursorPage<ConversationResponse> inbox = service.fetchInbox(cursor.encode(), 20, " Adewale ", seekerIdentity);

        assertThat(inbox.items()).isEmpty();
        assertThat(inbox.meta().nextCursor()).isNull();
        verify(conversationRepository).findInboxPage(
                seeker.getId(), cursor.timestamp(), cursor.id(), "%Adewale%", 21);
    }

    @Test
    void searchPatternEscapesWildcards() {
        assertThat(ConversationServiceImpl.toSearchPattern(null)).isEmpty();
        assertThat(ConversationServiceImpl.toSearchPattern("   ")).isEmpty();
        assertThat(ConversationServiceImpl.toSearchPattern("50%_off\\")).isEqualTo("%50\\%\\_off\\\\%");
    }

    @Test
    void unreadSummaryReturnsTotals() {
        UnreadSummaryProjection summary = mock(UnreadSummaryProjection.class);
        when(summary.getUnreadMessages()).thenReturn(7L);
        when(summary.getUnreadConversations()).thenReturn(2L);
        when(conversationRepository.summariseUnread(seeker.getId())).thenReturn(summary);

        UnreadSummaryResponse response = service.fetchUnreadSummary(seekerIdentity);

        assertThat(response.unreadMessages()).isEqualTo(7);
        assertThat(response.unreadConversations()).isEqualTo(2);
    }

    private static Conversation withLastMessage(Conversation conversation, Instant at) {
        conversation.setLastMessageId(UUID.randomUUID());
        conversation.setLastMessageAt(at);
        return conversation;
    }

    private static InboxRowProjection row(Conversation conversation, long unread) {
        return new InboxRowProjection() {
            @Override
            public UUID getId() {
                return conversation.getId();
            }

            @Override
            public Long getUnreadCount() {
                return unread;
            }
        };
    }

    private Listing listing(ListingRelationshipType relationshipType, boolean shareAddress) {
        State state = new State();
        state.setName("Osun");
        Lga lga = new Lga();
        lga.setName("Osogbo");
        return Listing.builder()
                .id(UUID.randomUUID())
                .friendlyId("PX-1001")
                .relationshipType(relationshipType)
                .status(ListingStatus.PUBLISHED)
                .addressLine("15 Adewale Street")
                .neighbourhood("Oke-Baale")
                .lga(lga)
                .state(state)
                .shareAddressWithSeekers(shareAddress)
                .owner(owner)
                .build();
    }

    private Conversation conversation(Listing listing) {
        return Conversation.builder()
                .id(UUID.randomUUID())
                .listing(listing)
                .seeker(seeker)
                .owner(owner)
                .listingAddressSnapshot("Oke-Baale, Osogbo, Osun")
                .build();
    }

    private static PropertyCoverProjection cover(UUID listingId, String url) {
        return new PropertyCoverProjection() {
            @Override
            public UUID getListingId() {
                return listingId;
            }

            @Override
            public String getUrl() {
                return url;
            }
        };
    }

    private static User user(String firstName, String lastName) {
        return User.builder().id(UUID.randomUUID()).firstname(firstName).lastname(lastName).build();
    }

    private static AuthenticationIdentity identity(User user) {
        return AuthenticationIdentity.builder().id(user.getId().toString()).build();
    }
}
