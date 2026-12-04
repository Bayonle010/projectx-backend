package com.project_x.listing.service;

import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PropertyPreferenceScoreCalculatorTests {

    private final PropertyPreferenceScoreCalculator calculator =
            new PropertyPreferenceScoreCalculator();

    @Test
    void learnedPreferenceBoostIsScaledAndCapped() {
        UUID stateId = UUID.randomUUID();
        SimilarPropertyFeatures candidate = new SimilarPropertyFeatures(
                UUID.randomUUID(), stateId, null, null, null, null,
                null, null, null, null, Instant.now(), Set.of()
        );
        PropertyPreferenceProfile profile = new PropertyPreferenceProfile(
                null,
                Map.of(
                        new PropertyPreferenceProfile.AffinityKey(
                                AffinityDimension.STATE,
                                stateId.toString()
                        ),
                        100D
                )
        );

        assertThat(calculator.calculate(candidate, profile)).isEqualTo(20);
    }
}
