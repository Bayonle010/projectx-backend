package com.project_x.listing.dto.internal;

import com.project_x.listing.dto.projection.SimilarPropertyFeaturesProjection;
import com.project_x.listing.enums.RentPaymentFrequency;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Lightweight immutable scoring model. Card fields are fetched separately
 * only for the final ranked properties returned to the client.
 */
public record SimilarPropertyFeatures(
        UUID id,
        UUID stateId,
        UUID lgaId,
        String neighbourhood,
        UUID propertyTypeId,
        Integer bedroomCount,
        BigDecimal rentAmount,
        RentPaymentFrequency rentPaymentFrequency,
        Double latitude,
        Double longitude,
        Instant createdAt,
        Set<UUID> amenityIds
) {
    /** Converts the database projection into the internal scoring model. */
    public static SimilarPropertyFeatures from(
            SimilarPropertyFeaturesProjection projection
    ) {
        return new SimilarPropertyFeatures(
                projection.getId(),
                projection.getStateId(),
                projection.getLgaId(),
                projection.getNeighbourhood(),
                projection.getPropertyTypeId(),
                projection.getBedroomCount(),
                projection.getRentAmount(),
                projection.getRentPaymentFrequency(),
                projection.getLatitude(),
                projection.getLongitude(),
                projection.getCreatedAt()
        );
    }

    public SimilarPropertyFeatures(
            UUID id,
            UUID stateId,
            UUID lgaId,
            String neighbourhood,
            UUID propertyTypeId,
            Integer bedroomCount,
            BigDecimal rentAmount,
            RentPaymentFrequency rentPaymentFrequency,
            Double latitude,
            Double longitude,
            Instant createdAt
    ) {
        this(id, stateId, lgaId, neighbourhood, propertyTypeId, bedroomCount, rentAmount,
                rentPaymentFrequency, latitude, longitude, createdAt, Set.of());
    }

    public SimilarPropertyFeatures withAmenityIds(Set<UUID> amenities) {
        // Amenities use a separate batch query to avoid multiplying feature rows.
        return new SimilarPropertyFeatures(
                id, stateId, lgaId, neighbourhood, propertyTypeId, bedroomCount, rentAmount,
                rentPaymentFrequency, latitude, longitude, createdAt,
                Set.copyOf(amenities)
        );
    }
}
