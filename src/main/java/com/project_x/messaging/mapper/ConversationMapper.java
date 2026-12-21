package com.project_x.messaging.mapper;

import com.project_x.listing.entity.Listing;
import com.project_x.listing.enums.ListingRelationshipType;
import com.project_x.messaging.dto.response.ConversationLastMessageResponse;
import com.project_x.messaging.dto.response.ConversationListingResponse;
import com.project_x.messaging.dto.response.ConversationParticipantResponse;
import com.project_x.messaging.dto.response.ConversationResponse;
import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.enums.ConversationParticipantRole;
import com.project_x.user.entity.User;

import java.util.UUID;

/** Builds a conversation as one participant sees it. Expects listing, seeker and owner loaded. */
public final class ConversationMapper {

    private ConversationMapper() {
    }

    public static ConversationResponse toResponse(Conversation conversation, UUID viewerId, long unreadCount) {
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
                .unreadCount(unreadCount)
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
