package com.project_x.interaction.repository;

import com.project_x.interaction.entity.UserPropertyInteraction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface UserPropertyInteractionRepository
        extends JpaRepository<UserPropertyInteraction, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO user_property_interactions (
                id,
                user_id,
                listing_id,
                interaction_type,
                occurred_at,
                metadata,
                recorded_at
            ) VALUES (
                :eventId,
                :userId,
                :listingId,
                :interactionType,
                :occurredAt,
                :metadata,
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("eventId") UUID eventId,
            @Param("userId") UUID userId,
            @Param("listingId") UUID listingId,
            @Param("interactionType") String interactionType,
            @Param("occurredAt") Instant occurredAt,
            @Param("metadata") String metadata
    );
}
