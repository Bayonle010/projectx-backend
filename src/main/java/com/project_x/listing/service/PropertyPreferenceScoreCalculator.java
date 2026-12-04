package com.project_x.listing.service;

import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.interaction.enums.RentBand;
import com.project_x.listing.config.SimilarPropertyRankingPolicy;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.preference.entity.UserPropertyPreference;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Adds authenticated-user personalization to a candidate's objective score.
 * Onboarding choices provide the initial boost while learned interactions
 * adapt it over time. The combined boost is capped so similarity stays primary.
 */
@Component
public class PropertyPreferenceScoreCalculator {

    /** Returns the bounded preference contribution for one candidate. */
    public double calculate(
            SimilarPropertyFeatures candidate,
            PropertyPreferenceProfile profile
    ) {
        double learnedScore = learnedScore(candidate, profile)
                * SimilarPropertyRankingPolicy.LEARNED_PREFERENCE_MULTIPLIER;
        double onboardingScore = Math.min(
                SimilarPropertyRankingPolicy.MAX_ONBOARDING_BOOST,
                onboardingScore(candidate, profile.onboardingPreference())
        );

        return clamp(
                learnedScore + onboardingScore,
                SimilarPropertyRankingPolicy.MAX_PERSONAL_PREFERENCE_BOOST
        );
    }

    private double learnedScore(
            SimilarPropertyFeatures candidate,
            PropertyPreferenceProfile profile
    ) {
        double score = 0;
        score += score(profile, AffinityDimension.STATE, value(candidate.stateId()));
        score += score(profile, AffinityDimension.LGA, value(candidate.lgaId()));
        score += score(
                profile,
                AffinityDimension.NEIGHBOURHOOD,
                normalized(candidate.neighbourhood())
        );
        score += score(
                profile,
                AffinityDimension.PROPERTY_TYPE,
                value(candidate.propertyTypeId())
        );
        score += score(
                profile,
                AffinityDimension.BEDROOM_COUNT,
                candidate.bedroomCount() == null
                        ? null
                        : candidate.bedroomCount().toString()
        );
        score += score(
                profile,
                AffinityDimension.RENT_BAND,
                candidate.rentAmount() == null
                        ? null
                        : RentBand.from(candidate.rentAmount()).name()
        );
        score += score(
                profile,
                AffinityDimension.RENT_PAYMENT_FREQUENCY,
                candidate.rentPaymentFrequency() == null
                        ? null
                        : candidate.rentPaymentFrequency().name()
        );
        for (UUID amenityId : candidate.amenityIds()) {
            score += score(
                    profile,
                    AffinityDimension.AMENITY,
                    amenityId.toString()
            );
        }
        return score;
    }

    private double onboardingScore(
            SimilarPropertyFeatures candidate,
            UserPropertyPreference preference
    ) {
        if (preference == null) {
            return 0;
        }

        double score = 0;
        if (preference.getState() != null
                && Objects.equals(preference.getState().getId(), candidate.stateId())) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_STATE_SCORE;
        }
        if (preference.getLga() != null
                && Objects.equals(preference.getLga().getId(), candidate.lgaId())) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_LGA_SCORE;
        }
        if (normalized(preference.getNeighbourhood()) != null
                && normalized(preference.getNeighbourhood()).equals(
                        normalized(candidate.neighbourhood())
                )) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_NEIGHBOURHOOD_SCORE;
        }
        if (candidate.propertyTypeId() != null
                && preference.getPropertyTypes() != null
                && preference.getPropertyTypes().stream().anyMatch(type ->
                candidate.propertyTypeId().equals(type.getId()))) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_PROPERTY_TYPE_SCORE;
        }
        if (matchesBedroom(preference.getBedroomCount(), candidate.bedroomCount())) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_BEDROOM_SCORE;
        }
        if (matchesRent(preference, candidate.rentAmount())) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_RENT_SCORE;
        }
        if (preference.getRentPaymentFrequency() != null
                && preference.getRentPaymentFrequency()
                == candidate.rentPaymentFrequency()) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_PAYMENT_FREQUENCY_SCORE;
        }
        if (preference.getAmenities() != null
                && preference.getAmenities().stream().anyMatch(amenity ->
                candidate.amenityIds().contains(amenity.getId()))) {
            score += SimilarPropertyRankingPolicy.ONBOARDING_AMENITY_SCORE;
        }
        return score;
    }

    private double score(
            PropertyPreferenceProfile profile,
            AffinityDimension dimension,
            String value
    ) {
        if (value == null) {
            return 0;
        }
        return profile.learnedScores().getOrDefault(
                new PropertyPreferenceProfile.AffinityKey(dimension, value),
                0D
        );
    }

    private boolean matchesBedroom(Integer preferred, Integer candidate) {
        // A studio (0) also matches a 1-bedroom preference by product policy.
        return preferred != null && candidate != null
                && (preferred.equals(candidate)
                || (preferred == 1 && candidate == 0));
    }

    private boolean matchesRent(
            UserPropertyPreference preference,
            BigDecimal candidateRent
    ) {
        if (candidateRent == null
                || (preference.getMinRent() == null
                && preference.getMaxRent() == null)) {
            return false;
        }
        return (preference.getMinRent() == null
                || candidateRent.compareTo(preference.getMinRent()) >= 0)
                && (preference.getMaxRent() == null
                || candidateRent.compareTo(preference.getMaxRent()) <= 0);
    }

    private String value(UUID value) {
        return value == null ? null : value.toString();
    }

    private String normalized(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim().toLowerCase(Locale.ROOT);
    }

    private double clamp(double score, double limit) {
        return Math.max(-limit, Math.min(limit, score));
    }
}
