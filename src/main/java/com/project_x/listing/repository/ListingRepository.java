package com.project_x.listing.repository;

import com.project_x.coverage.projection.StateCoverageCountProjection;
import com.project_x.listing.dto.projection.ListingAmenityReferenceProjection;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.dto.projection.SimilarPropertyFeaturesProjection;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.enums.ListingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ListingRepository
        extends JpaRepository<Listing, UUID>, JpaSpecificationExecutor<Listing> {

    /**
     * Reserves a friendly ID and creates the draft in one atomic statement.
     * PostgreSQL returns zero when any unique value conflicts, allowing the
     * caller to generate another reference without aborting its transaction.
     */
    @Modifying
    @Query(value = """
            INSERT INTO listings (
                id, friendly_id, status, owner_id, created_at, updated_at
            ) VALUES (
                :id, :friendlyId, 'DRAFT', :ownerId, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            )
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertNewDraft(
            @Param("id") UUID id,
            @Param("friendlyId") String friendlyId,
            @Param("ownerId") UUID ownerId
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Optional<Listing> findByIdAndOwnerId(
            UUID id,
            UUID ownerId
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Optional<Listing> findWithDetailsByIdAndOwnerId(
            UUID id,
            UUID ownerId
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Page<Listing> findByOwnerId(
            UUID ownerId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Page<Listing> findByOwnerIdAndStatus(
            UUID ownerId,
            ListingStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Page<Listing> findByStatus(ListingStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    Optional<Listing> findByIdAndStatus(
            UUID id,
            ListingStatus status
    );

    // Fetch only scalar fields needed to score the source property.
    @Query("""
            SELECT listing.id AS id,
                   state.id AS stateId,
                   lga.id AS lgaId,
                   listing.neighbourhood AS neighbourhood,
                   propertyType.id AS propertyTypeId,
                   listing.bedroomCount AS bedroomCount,
                   listing.rentAmount AS rentAmount,
                   listing.rentPaymentFrequency AS rentPaymentFrequency,
                   listing.latitude AS latitude,
                   listing.longitude AS longitude,
                   listing.createdAt AS createdAt
            FROM Listing listing
            LEFT JOIN listing.state state
            LEFT JOIN listing.lga lga
            LEFT JOIN listing.propertyType propertyType
            WHERE listing.id = :id
              AND listing.status = :status
            """)
    Optional<SimilarPropertyFeaturesProjection> findSimilaritySourceFeatures(
            @Param("id") UUID id,
            @Param("status") ListingStatus status
    );

    // Keep the bounded candidate pool lightweight until ranking is complete.
    @Query("""
            SELECT listing.id AS id,
                   state.id AS stateId,
                   lga.id AS lgaId,
                   listing.neighbourhood AS neighbourhood,
                   propertyType.id AS propertyTypeId,
                   listing.bedroomCount AS bedroomCount,
                   listing.rentAmount AS rentAmount,
                   listing.rentPaymentFrequency AS rentPaymentFrequency,
                   listing.latitude AS latitude,
                   listing.longitude AS longitude,
                   listing.createdAt AS createdAt
            FROM Listing listing
            LEFT JOIN listing.state state
            LEFT JOIN listing.lga lga
            LEFT JOIN listing.propertyType propertyType
            WHERE listing.id IN :ids
              AND listing.status = :status
            """)
    List<SimilarPropertyFeaturesProjection> findSimilarityCandidateFeatures(
            @Param("ids") List<UUID> ids,
            @Param("status") ListingStatus status
    );

    // Load collection IDs separately to avoid a row per amenity in the feature query.
    @Query("""
            SELECT listing.id AS listingId,
                   amenity.id AS amenityId
            FROM Listing listing
            JOIN listing.amenities amenity
            WHERE listing.id IN :ids
            """)
    List<ListingAmenityReferenceProjection> findAmenityReferences(
            @Param("ids") List<UUID> ids
    );

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "propertyType",
            "amenities"
    })
    @Query("SELECT listing FROM Listing listing WHERE listing.id = :id")
    Optional<Listing> findPreferenceSignalsById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "owner",
            "propertyType"
    })
    List<Listing> findByIdIn(List<UUID> ids);

    @Query("""
            SELECT l.id AS id, l.friendlyId AS friendlyId,
                   l.relationshipType AS relationshipType,
                   t.id AS propertyTypeId, t.name AS propertyTypeName,
                   l.bedroomCount AS bedroomCount, l.bathroomCount AS bathroomCount,
                   l.toiletCount AS toiletCount,
                   s.id AS stateId, s.name AS stateName,
                   a.id AS lgaId, a.name AS lgaName,
                   l.neighbourhood AS neighbourhood, l.rentAmount AS rentAmount,
                   l.rentPaymentFrequency AS rentPaymentFrequency,
                   o.id AS ownerId, o.firstname AS ownerFirstName,
                   o.lastname AS ownerLastName, o.avatar AS ownerAvatar,
                   l.createdAt AS createdAt
            FROM Listing l
            LEFT JOIN l.propertyType t
            LEFT JOIN l.state s
            LEFT JOIN l.lga a
            LEFT JOIN l.owner o
            WHERE l.id IN :ids
            """)
    List<PropertyCardProjection> findPropertyCardsByIdIn(@Param("ids") List<UUID> ids);

    boolean existsByPropertyType_Id(UUID propertyTypeId);

    boolean existsByVideoPublicId(String videoPublicId);

    boolean existsByProofOfOwnershipUrl(String proofOfOwnershipUrl);

    boolean existsByWaterSources_Id(UUID waterSourceId);

    long countByOwner_Id(UUID ownerId);

    long countByOwner_IdAndStatus(
            UUID ownerId,
            ListingStatus status
    );

    @Query("""
            SELECT
                listing.state.id AS stateId,
                listing.state.name AS stateName,
                COUNT(listing.id) AS availableListingCount
            FROM Listing listing
            WHERE listing.status = :status
              AND listing.state IS NOT NULL
            GROUP BY listing.state.id, listing.state.name
            ORDER BY listing.state.name ASC
            """)
    List<StateCoverageCountProjection> findStateCoverageByStatus(
            @Param("status") ListingStatus status
    );
}
