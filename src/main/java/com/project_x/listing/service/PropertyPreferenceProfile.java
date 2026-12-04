package com.project_x.listing.service;

import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.preference.entity.UserPropertyPreference;

import java.util.Map;

/**
 * Immutable snapshot of a user's explicit onboarding preference and decayed
 * behavioural affinities used for one ranking operation.
 */
public record PropertyPreferenceProfile(
        UserPropertyPreference onboardingPreference,
        Map<AffinityKey, Double> learnedScores
) {
    public static PropertyPreferenceProfile empty() {
        return new PropertyPreferenceProfile(null, Map.of());
    }

    /** Identifies one learned preference dimension and its stored value. */
    public record AffinityKey(AffinityDimension dimension, String value) {
    }
}
