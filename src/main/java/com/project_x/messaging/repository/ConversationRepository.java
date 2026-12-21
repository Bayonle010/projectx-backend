package com.project_x.messaging.repository;

import com.project_x.messaging.entity.Conversation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    /**
     * Creates the conversation unless the seeker already has one for this
     * listing, so two taps at once still produce a single conversation.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO conversations (
                id, listing_id, seeker_id, owner_id,
                listing_address_snapshot, listing_thumbnail_snapshot, created_at
            ) VALUES (
                :id, :listingId, :seekerId, :ownerId,
                :addressSnapshot, :thumbnailSnapshot, CURRENT_TIMESTAMP
            )
            ON CONFLICT (listing_id, seeker_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("listingId") UUID listingId,
            @Param("seekerId") UUID seekerId,
            @Param("ownerId") UUID ownerId,
            @Param("addressSnapshot") String addressSnapshot,
            @Param("thumbnailSnapshot") String thumbnailSnapshot
    );

    @EntityGraph(attributePaths = {"listing", "seeker", "owner"})
    Optional<Conversation> findByListing_IdAndSeeker_Id(UUID listingId, UUID seekerId);

    /** Loads a conversation only when the user is one of its two participants. */
    @EntityGraph(attributePaths = {"listing", "seeker", "owner"})
    @Query("""
            SELECT c FROM Conversation c
            WHERE c.id = :conversationId
              AND (c.seeker.id = :userId OR c.owner.id = :userId)
            """)
    Optional<Conversation> findForParticipant(
            @Param("conversationId") UUID conversationId,
            @Param("userId") UUID userId
    );

    /**
     * Points the conversation at a new message unless a newer one is already
     * recorded, so two near-simultaneous sends cannot leave an older preview.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE conversations
            SET last_message_id = :messageId,
                last_message_sender_id = :senderId,
                last_message_preview = :preview,
                last_message_at = :sentAt
            WHERE id = :conversationId
              AND (last_message_at IS NULL OR last_message_at <= :sentAt)
            """, nativeQuery = true)
    int updateLastMessage(
            @Param("conversationId") UUID conversationId,
            @Param("messageId") UUID messageId,
            @Param("senderId") UUID senderId,
            @Param("preview") String preview,
            @Param("sentAt") Instant sentAt
    );
}
