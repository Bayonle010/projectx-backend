package com.project_x.listing.service;

import com.project_x.listing.config.SimilarPropertyRankingPolicy;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Calculates objective similarity between the property being viewed and a
 * candidate. The dimensions total a maximum base score of 100 points.
 */
@Component
public class PropertySimilarityScoreCalculator {

    /** Combines type, location, bedrooms, rent, payment and amenities. */
    public double calculate(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        return propertyTypeScore(source, candidate)
                + locationScore(source, candidate)
                + bedroomScore(source, candidate)
                + rentScore(source, candidate)
                + paymentFrequencyScore(source, candidate)
                + amenityScore(source, candidate);
    }

    private double propertyTypeScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        if (source.propertyTypeId() == null
                || candidate.propertyTypeId() == null) {
            return 0;
        }
        return source.propertyTypeId().equals(candidate.propertyTypeId())
                ? SimilarPropertyRankingPolicy.SAME_PROPERTY_TYPE_SCORE
                : 0;
    }

    private double locationScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        if (source.lgaId() != null
                && source.lgaId().equals(candidate.lgaId())) {
            return SimilarPropertyRankingPolicy.SAME_LGA_SCORE;
        }
        if (source.stateId() != null
                && source.stateId().equals(candidate.stateId())) {
            return SimilarPropertyRankingPolicy.SAME_STATE_SCORE;
        }
        return 0;
    }

    private double bedroomScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        Integer sourceBedrooms = source.bedroomCount();
        Integer candidateBedrooms = candidate.bedroomCount();
        if (sourceBedrooms == null || candidateBedrooms == null) {
            return 0;
        }
        int difference = Math.abs(sourceBedrooms - candidateBedrooms);
        if (difference == 0) {
            return SimilarPropertyRankingPolicy.EXACT_BEDROOM_SCORE;
        }
        return difference == 1
                ? SimilarPropertyRankingPolicy.NEAR_BEDROOM_SCORE
                : 0;
    }

    private double rentScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        BigDecimal sourceRent = annualRent(source);
        BigDecimal candidateRent = annualRent(candidate);
        if (sourceRent == null || candidateRent == null) {
            return 0;
        }
        if (sourceRent.compareTo(candidateRent) == 0) {
            return SimilarPropertyRankingPolicy.RENT_WITHIN_TEN_PERCENT_SCORE;
        }
        if (sourceRent.signum() <= 0) {
            return 0;
        }

        BigDecimal differenceRatio = sourceRent.subtract(candidateRent)
                .abs()
                .divide(sourceRent, 6, RoundingMode.HALF_UP);
        if (differenceRatio.compareTo(BigDecimal.valueOf(0.10)) <= 0) {
            return SimilarPropertyRankingPolicy.RENT_WITHIN_TEN_PERCENT_SCORE;
        }
        if (differenceRatio.compareTo(BigDecimal.valueOf(0.25)) <= 0) {
            return SimilarPropertyRankingPolicy.RENT_WITHIN_TWENTY_FIVE_PERCENT_SCORE;
        }
        if (differenceRatio.compareTo(BigDecimal.valueOf(0.50)) <= 0) {
            return SimilarPropertyRankingPolicy.RENT_WITHIN_FIFTY_PERCENT_SCORE;
        }
        return 0;
    }

    private BigDecimal annualRent(SimilarPropertyFeatures listing) {
        // Use one time basis so equivalent monthly and annual rents match.
        if (listing.rentAmount() == null
                || listing.rentPaymentFrequency() == null) {
            return null;
        }
        return switch (listing.rentPaymentFrequency()) {
            case MONTHLY -> listing.rentAmount().multiply(
                    BigDecimal.valueOf(12)
            );
            case BIANNUAL -> listing.rentAmount().multiply(
                    BigDecimal.valueOf(2)
            );
            case ANNUALLY -> listing.rentAmount();
        };
    }

    private double paymentFrequencyScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        return source.rentPaymentFrequency() != null
                && source.rentPaymentFrequency()
                == candidate.rentPaymentFrequency()
                ? SimilarPropertyRankingPolicy.SAME_PAYMENT_FREQUENCY_SCORE
                : 0;
    }

    private double amenityScore(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate
    ) {
        Set<UUID> sourceAmenities = source.amenityIds();
        Set<UUID> candidateAmenities = candidate.amenityIds();
        // Jaccard similarity avoids favouring longer amenity lists by default.
        Set<UUID> combined = new HashSet<>(sourceAmenities);
        combined.addAll(candidateAmenities);

        if (combined.isEmpty()) {
            return SimilarPropertyRankingPolicy.AMENITY_SCORE;
        }

        Set<UUID> shared = new HashSet<>(sourceAmenities);
        shared.retainAll(candidateAmenities);
        return SimilarPropertyRankingPolicy.AMENITY_SCORE
                * shared.size() / combined.size();
    }

}
