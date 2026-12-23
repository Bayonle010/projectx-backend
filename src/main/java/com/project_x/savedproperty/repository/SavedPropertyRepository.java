package com.project_x.savedproperty.repository;

import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.PropertyCardQuery;
import com.project_x.savedproperty.dto.SavedPropertyCardProjection;
import com.project_x.savedproperty.entity.SavedProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface SavedPropertyRepository
        extends JpaRepository<SavedProperty, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            INSERT INTO saved_properties (
                id, user_id, listing_id, created_at
            ) VALUES (
                :id, :userId, :listingId, CURRENT_TIMESTAMP
            )
            ON CONFLICT (user_id, listing_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("listingId") UUID listingId
    );

    Optional<SavedProperty> findByUser_IdAndListing_Id(
            UUID userId,
            UUID listingId
    );

    boolean existsByUser_IdAndListing_Id(UUID userId, UUID listingId);

    /** Which of the given listings the user has bookmarked. */
    @Query("SELECT sp.listing.id FROM SavedProperty sp"
            + " WHERE sp.user.id = :userId AND sp.listing.id IN :listingIds")
    Set<UUID> findBookmarkedListingIds(
            @Param("userId") UUID userId,
            @Param("listingIds") Collection<UUID> listingIds
    );

    String CARD_SELECT = "SELECT sp.id AS savedPropertyId, sp.createdAt AS savedAt, "
            + PropertyCardQuery.FIELDS + " FROM SavedProperty sp JOIN sp.listing l "
            + PropertyCardQuery.JOINS;

    @Query(CARD_SELECT + " WHERE sp.user.id = :userId AND l.id = :listingId")
    Optional<SavedPropertyCardProjection> findSavedCard(
            @Param("userId") UUID userId,
            @Param("listingId") UUID listingId
    );

    @Query(value = CARD_SELECT + " WHERE sp.user.id = :userId AND l.status = :status"
            + " ORDER BY sp.createdAt DESC, sp.id DESC",
            countQuery = "SELECT COUNT(sp) FROM SavedProperty sp JOIN sp.listing l"
                    + " WHERE sp.user.id = :userId AND l.status = :status")
    Page<SavedPropertyCardProjection> findSavedCards(
            @Param("userId") UUID userId,
            @Param("status") ListingStatus status,
            Pageable pageable
    );
}
