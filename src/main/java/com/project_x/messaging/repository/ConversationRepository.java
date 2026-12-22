package com.project_x.messaging.repository;

import com.project_x.messaging.entity.Conversation;
import com.project_x.messaging.projection.ConversationParticipantsProjection;
import com.project_x.messaging.projection.InboxRowProjection;
import com.project_x.messaging.projection.UnreadSummaryProjection;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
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

    /**
     * Records that the seeker is being emailed now, unless they were emailed
     * after {@code cutoff}. Returns 1 when this caller may send the email, so
     * two reminders handled at once still send only one.
     */
    @Modifying
    @Query(value = """
            UPDATE conversations
            SET seeker_reminded_at = :now
            WHERE id = :conversationId
              AND (seeker_reminded_at IS NULL OR seeker_reminded_at <= :cutoff)
            """, nativeQuery = true)
    int claimSeekerReminder(
            @Param("conversationId") UUID conversationId,
            @Param("now") Instant now,
            @Param("cutoff") Instant cutoff
    );

    /** Same as {@link #claimSeekerReminder} for the owner. */
    @Modifying
    @Query(value = """
            UPDATE conversations
            SET owner_reminded_at = :now
            WHERE id = :conversationId
              AND (owner_reminded_at IS NULL OR owner_reminded_at <= :cutoff)
            """, nativeQuery = true)
    int claimOwnerReminder(
            @Param("conversationId") UUID conversationId,
            @Param("now") Instant now,
            @Param("cutoff") Instant cutoff
    );

    /** Undoes a claim whose email could not be sent, so a retry is not blocked for an hour. */
    @Modifying
    @Query(value = """
            UPDATE conversations
            SET seeker_reminded_at = CASE WHEN seeker_reminded_at = :claimedAt THEN NULL ELSE seeker_reminded_at END,
                owner_reminded_at = CASE WHEN owner_reminded_at = :claimedAt THEN NULL ELSE owner_reminded_at END
            WHERE id = :conversationId
            """, nativeQuery = true)
    int releaseReminder(
            @Param("conversationId") UUID conversationId,
            @Param("claimedAt") Instant claimedAt
    );

    /** Just the two participant ids, for checks that do not need the conversation itself. */
    @Query("""
            SELECT c.seeker.id AS seekerId, c.owner.id AS ownerId
            FROM Conversation c
            WHERE c.id = :conversationId
            """)
    Optional<ConversationParticipantsProjection> findParticipants(@Param("conversationId") UUID conversationId);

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

    /**
     * One page of the viewer's inbox, newest activity first. Conversations
     * without messages are left out, so an owner only sees a conversation once
     * the seeker writes. Pass the cursor sentinels for the first page.
     */
    @Query(value = """
            SELECT c.id AS "id",
                   (SELECT COUNT(*) FROM messages m
                    WHERE m.conversation_id = c.id
                      AND m.sender_id <> :userId
                      AND m.read_at IS NULL) AS "unreadCount"
            FROM conversations c
            JOIN users seeker ON seeker.id = c.seeker_id
            JOIN users owner ON owner.id = c.owner_id
            WHERE (c.seeker_id = :userId OR c.owner_id = :userId)
              AND c.last_message_at IS NOT NULL
              AND (c.last_message_at, c.id) < (:beforeAt, :beforeId)
              AND (
                    :searchPattern = ''
                    OR c.listing_address_snapshot ILIKE :searchPattern ESCAPE '\\'
                    OR (CASE WHEN c.seeker_id = :userId
                             THEN CONCAT(owner.firstname, ' ', owner.lastname)
                             ELSE CONCAT(seeker.firstname, ' ', seeker.lastname)
                        END) ILIKE :searchPattern ESCAPE '\\'
              )
            ORDER BY c.last_message_at DESC, c.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<InboxRowProjection> findInboxPage(
            @Param("userId") UUID userId,
            @Param("beforeAt") Instant beforeAt,
            @Param("beforeId") UUID beforeId,
            @Param("searchPattern") String searchPattern,
            @Param("limit") int limit
    );

    @EntityGraph(attributePaths = {"listing", "seeker", "owner"})
    List<Conversation> findByIdIn(Collection<UUID> ids);

    @Query(value = """
            SELECT COUNT(*) AS "unreadMessages",
                   COUNT(DISTINCT m.conversation_id) AS "unreadConversations"
            FROM messages m
            JOIN conversations c ON c.id = m.conversation_id
            WHERE (c.seeker_id = :userId OR c.owner_id = :userId)
              AND m.sender_id <> :userId
              AND m.read_at IS NULL
            """, nativeQuery = true)
    UnreadSummaryProjection summariseUnread(@Param("userId") UUID userId);
}
