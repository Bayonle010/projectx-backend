package com.project_x.listing.dto.projection;

import com.project_x.listing.enums.ListingRelationshipType;
import com.project_x.listing.enums.RentPaymentFrequency;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Scalar fields required to render a public property card. */
public interface PropertyCardProjection {
    UUID getId();
    String getFriendlyId();
    ListingRelationshipType getRelationshipType();
    UUID getPropertyTypeId();
    String getPropertyTypeName();
    Integer getBedroomCount();
    Integer getBathroomCount();
    Integer getToiletCount();
    UUID getStateId();
    String getStateName();
    UUID getLgaId();
    String getLgaName();
    String getNeighbourhood();
    BigDecimal getRentAmount();
    RentPaymentFrequency getRentPaymentFrequency();
    UUID getOwnerId();
    String getOwnerFirstName();
    String getOwnerLastName();
    String getOwnerAvatar();
    Instant getCreatedAt();
}
