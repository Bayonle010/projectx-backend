package com.project_x.messaging.repository;

import com.project_x.messaging.entity.Message;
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
}
