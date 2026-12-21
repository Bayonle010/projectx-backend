package com.project_x.messaging.service.impl;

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
import com.project_x.messaging.dto.response.ConversationLastMessageResponse;
import com.project_x.messaging.dto.response.ConversationListingResponse;
import com.project_x.messaging.dto.response.ConversationParticipantResponse;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.enums.ConversationParticipantRole;
import com.project_x.messaging.repository.ConversationRepository;
import com.project_x.messaging.service.ConversationService;
import com.project_x.messaging.service.StartConversationResult;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private static final int COVER_IMAGE_POSITION = 0;

    private final ConversationRepository conversationRepository;
    private final ListingRepository listingRepository;
    private final ListingImageRepository listingImageRepository;
    private final UserService userService;

    @Override
    @Transactional
    public StartConversationResult start(
            UUID listingId,
            AuthenticationIdentity authenticationIdentity
    ) {
        User seeker = userService.fetchAuthenticatedUser(authenticationIdentity);

        // An existing conversation stays reachable even if the listing was archived since.
        Optional<Conversation> existing = conversationRepository.findByListing_IdAndSeeker_Id(listingId, seeker.getId());
        if (existing.isPresent()) {
            return new StartConversationResult(toResponse(existing.get(), seeker.getId()), false);
        }

        Listing listing = listingRepository
                .findByIdAndStatus(listingId, ListingStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("Published property not found"));

        User owner = listing.getOwner();
        if (owner == null) {
            throw new ResourceNotFoundException("Property owner not found");
        }
        if (owner.getId().equals(seeker.getId())) {
            throw new BadRequestException("You cannot start a conversation about your own property");
        }

        int inserted = conversationRepository.insertIfAbsent(
                UUID.randomUUID(),
                listing.getId(),
                seeker.getId(),
                owner.getId(),
                buildSeekerVisibleAddress(listing),
                fetchCoverImageUrl(listing.getId())
        );

        Conversation conversation = conversationRepository
                .findByListing_IdAndSeeker_Id(listingId, seeker.getId())
                .orElseThrow(() -> new IllegalStateException("Conversation could not be loaded"));

        return new StartConversationResult(toResponse(conversation, seeker.getId()), inserted == 1);
    }

    @Override
    @Transactional(readOnly = true)
    public ConversationResponse fetch(
            UUID conversationId,
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);

        // Non-participants get the same 404 as a missing id, so ids cannot be probed.
        Conversation conversation = conversationRepository
                .findForParticipant(conversationId, user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));

        return toResponse(conversation, user.getId());
    }

    /**
     * Mirrors the listing page: the exact street address is included only when
     * the owner chose to share it with seekers.
     */
    public static String buildSeekerVisibleAddress(Listing listing) {
        List<String> parts = new ArrayList<>();

        if (Boolean.TRUE.equals(listing.getShareAddressWithSeekers())) {
            addIfPresent(parts, listing.getAddressLine());
        }
        addIfPresent(parts, listing.getNeighbourhood());

        Lga lga = listing.getLga();
        if (lga != null) {
            addIfPresent(parts, lga.getName());
        }
        State state = listing.getState();
        if (state != null) {
            addIfPresent(parts, state.getName());
        }

        return parts.isEmpty() ? null : String.join(", ", parts);
    }

    private static void addIfPresent(List<String> parts, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        String trimmed = value.trim();
        boolean duplicate = parts.stream().anyMatch(part -> part.equalsIgnoreCase(trimmed));
        if (!duplicate) {
            parts.add(trimmed);
        }
    }

    private String fetchCoverImageUrl(UUID listingId) {
        return listingImageRepository
                .findByListing_IdInAndPosition(List.of(listingId), COVER_IMAGE_POSITION)
                .stream()
                .map(PropertyCoverProjection::getUrl)
                .findFirst()
                .orElse(null);
    }

    private ConversationResponse toResponse(Conversation conversation, UUID viewerId) {
        Listing listing = conversation.getListing();
        ConversationParticipantRole ownerRole = ownerRole(listing.getRelationshipType());
        boolean viewerIsSeeker = conversation.getSeeker().getId().equals(viewerId);

        User counterpart = viewerIsSeeker ? conversation.getOwner() : conversation.getSeeker();
        ConversationParticipantRole counterpartRole = viewerIsSeeker ? ownerRole : ConversationParticipantRole.SEEKER;

        return ConversationResponse.builder()
                .id(conversation.getId())
                .myRole(viewerIsSeeker ? ConversationParticipantRole.SEEKER : ownerRole)
                .counterpart(ConversationParticipantResponse.builder()
                        .id(counterpart.getId())
                        .firstName(counterpart.getFirstname())
                        .lastName(counterpart.getLastname())
                        .avatar(counterpart.getAvatar())
                        .role(counterpartRole)
                        .build())
                .listing(ConversationListingResponse.builder()
                        .id(listing.getId())
                        .friendlyId(listing.getFriendlyId())
                        .address(conversation.getListingAddressSnapshot())
                        .thumbnailUrl(conversation.getListingThumbnailSnapshot())
                        .build())
                .lastMessage(toLastMessage(conversation, viewerId))
                .createdAt(conversation.getCreatedAt())
                .build();
    }

    private static ConversationLastMessageResponse toLastMessage(Conversation conversation, UUID viewerId) {
        if (conversation.getLastMessageId() == null) {
            return null;
        }
        return ConversationLastMessageResponse.builder()
                .id(conversation.getLastMessageId())
                .senderId(conversation.getLastMessageSenderId())
                .mine(viewerId.equals(conversation.getLastMessageSenderId()))
                .preview(conversation.getLastMessagePreview())
                .sentAt(conversation.getLastMessageAt())
                .build();
    }

    private static ConversationParticipantRole ownerRole(ListingRelationshipType relationshipType) {
        return relationshipType == ListingRelationshipType.AGENT
                ? ConversationParticipantRole.AGENT
                : ConversationParticipantRole.OWNER;
    }
}
