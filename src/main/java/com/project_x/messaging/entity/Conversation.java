package com.project_x.messaging.entity;

import com.project_x.listing.entity.Listing;
import com.project_x.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * One-to-one conversation between a house seeker and the user who posted a
 * listing. A seeker has at most one conversation per listing.
 */
@Entity
@Table(
        name = "conversations",
        uniqueConstraints = @UniqueConstraint(name = "uk_conversation_listing_seeker", columnNames = {"listing_id", "seeker_id"}),
        indexes = {
                @Index(name = "idx_conversation_seeker", columnList = "seeker_id"),
                @Index(name = "idx_conversation_owner", columnList = "owner_id"),
                @Index(name = "idx_conversation_seeker_last_message", columnList = "seeker_id, last_message_at"),
                @Index(name = "idx_conversation_owner_last_message", columnList = "owner_id, last_message_at")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false, updatable = false, foreignKey = @ForeignKey(name = "fk_conversation_listing"))
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seeker_id", nullable = false, updatable = false, foreignKey = @ForeignKey(name = "fk_conversation_seeker"))
    private User seeker;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false, updatable = false, foreignKey = @ForeignKey(name = "fk_conversation_owner"))
    private User owner;

    /** Address as seekers saw it when the conversation started. */
    @Column(name = "listing_address_snapshot", length = 500)
    private String listingAddressSnapshot;

    /** Cover image URL when the conversation started. */
    @Column(name = "listing_thumbnail_snapshot", length = 1000)
    private String listingThumbnailSnapshot;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /* Denormalised copy of the newest message, so the inbox needs no per-row lookup. */

    @Column(name = "last_message_id")
    private UUID lastMessageId;

    @Column(name = "last_message_sender_id")
    private UUID lastMessageSenderId;

    @Column(name = "last_message_preview", length = 200)
    private String lastMessagePreview;

    @Column(name = "last_message_at")
    private Instant lastMessageAt;

    /** When the seeker was last emailed about unread messages here; at most one email an hour. */
    @Column(name = "seeker_reminded_at")
    private Instant seekerRemindedAt;

    /** When the owner was last emailed about unread messages here; at most one email an hour. */
    @Column(name = "owner_reminded_at")
    private Instant ownerRemindedAt;
}
