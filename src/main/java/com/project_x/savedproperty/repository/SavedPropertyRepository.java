package com.project_x.savedproperty.repository;

import com.project_x.listing.enums.ListingStatus;
import com.project_x.savedproperty.entity.SavedProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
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

    @EntityGraph(attributePaths = {
            "listing",
            "listing.state",
            "listing.lga",
            "listing.owner",
            "listing.propertyType"
    })
    Optional<SavedProperty> findByUser_IdAndListing_Id(
            UUID userId,
            UUID listingId
    );

    @EntityGraph(attributePaths = {
            "listing",
            "listing.state",
            "listing.lga",
            "listing.owner",
            "listing.propertyType"
    })
    Page<SavedProperty> findByUser_IdAndListing_Status(
            UUID userId,
            ListingStatus status,
            Pageable pageable
    );
}
