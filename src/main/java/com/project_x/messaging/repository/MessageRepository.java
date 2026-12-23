package com.project_x.messaging.repository;

import com.project_x.messaging.entity.Message;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {

    /**
     * Saves the message unless this sender already used the clientMessageId,
     * so concurrent retries of one send still store a single message.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO messages (
                id, conversation_id, sender_id, client_message_id, body, created_at
            ) VALUES (
                :id, :conversationId, :senderId, :clientMessageId, :body, :createdAt
            )
            ON CONFLICT (sender_id, client_message_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("conversationId") UUID conversationId,
            @Param("senderId") UUID senderId,
            @Param("clientMessageId") UUID clientMessageId,
            @Param("body") String body,
            @Param("createdAt") Instant createdAt
    );

    Optional<Message> findBySender_IdAndClientMessageId(UUID senderId, UUID clientMessageId);

    /** Newest messages first. */
    @Query(value = """
            SELECT * FROM messages
            WHERE conversation_id = :conversationId
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Message> findLatest(
            @Param("conversationId") UUID conversationId,
            @Param("limit") int limit
    );

    /** Messages older than the cursor message, newest first; id breaks ties on equal timestamps. */
    @Query(value = """
            SELECT * FROM messages
            WHERE conversation_id = :conversationId
              AND (created_at, id) < (:beforeCreatedAt, :beforeId)
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Message> findBefore(
            @Param("conversationId") UUID conversationId,
            @Param("beforeCreatedAt") Instant beforeCreatedAt,
            @Param("beforeId") UUID beforeId,
            @Param("limit") int limit
    );

    /** Messages in the conversation from the other participant that the viewer has not read. */
    long countByConversation_IdAndSender_IdNotAndReadAtIsNull(UUID conversationId, UUID viewerId);

    /** Whether this sender has any message in the conversation besides the given one. */
    boolean existsByConversation_IdAndSender_IdAndIdNot(UUID conversationId, UUID senderId, UUID messageId);

    Optional<Message> findByIdAndConversation_Id(UUID id, UUID conversationId);

    /** A message with its sender and both participants, for the unread reminder. */
    @EntityGraph(attributePaths = {"sender", "conversation", "conversation.seeker", "conversation.owner"})
    @Query("SELECT m FROM Message m WHERE m.id = :id")
    Optional<Message> findForReminder(@Param("id") UUID id);

    /**
     * Marks every message the other participant sent, up to and including the
     * given position, as delivered. Already-delivered rows are left alone so
     * the first delivery time is kept.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE messages
            SET delivered_at = :at
            WHERE conversation_id = :conversationId
              AND sender_id <> :viewerId
              AND delivered_at IS NULL
              AND (created_at, id) <= (:upToCreatedAt, :upToId)
            """, nativeQuery = true)
    int markDeliveredUpTo(
            @Param("conversationId") UUID conversationId,
            @Param("viewerId") UUID viewerId,
            @Param("upToCreatedAt") Instant upToCreatedAt,
            @Param("upToId") UUID upToId,
            @Param("at") Instant at
    );

    /**
     * Marks every message the other participant sent, up to and including the
     * given position, as read. Reading implies delivery, so a missing
     * delivered_at is filled in with the same time.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            UPDATE messages
            SET read_at = :at,
                delivered_at = COALESCE(delivered_at, :at)
            WHERE conversation_id = :conversationId
              AND sender_id <> :viewerId
              AND read_at IS NULL
              AND (created_at, id) <= (:upToCreatedAt, :upToId)
            """, nativeQuery = true)
    int markReadUpTo(
            @Param("conversationId") UUID conversationId,
            @Param("viewerId") UUID viewerId,
            @Param("upToCreatedAt") Instant upToCreatedAt,
            @Param("upToId") UUID upToId,
            @Param("at") Instant at
    );
}
