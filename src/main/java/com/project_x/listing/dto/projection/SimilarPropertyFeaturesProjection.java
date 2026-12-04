package com.project_x.listing.dto.projection;

import com.project_x.listing.enums.RentPaymentFrequency;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Closed Spring Data projection for scoring fields. Query aliases map to these
 * getters, avoiding fully qualified DTO class names inside JPQL.
 */
public interface SimilarPropertyFeaturesProjection {

    UUID getId();

    UUID getStateId();

    UUID getLgaId();

    String getNeighbourhood();

    UUID getPropertyTypeId();

    Integer getBedroomCount();

    BigDecimal getRentAmount();

    RentPaymentFrequency getRentPaymentFrequency();

    Double getLatitude();

    Double getLongitude();

    Instant getCreatedAt();
}
