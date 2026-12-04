package com.project_x.listing.service;

import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.listing.enums.LocationMatchLevel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentLocationScoreCalculatorTests {

    private final CurrentLocationScoreCalculator calculator =
            new CurrentLocationScoreCalculator(25_000);

    @Test
    void nearbyCoordinatesReturnDistanceAndNearbyMatch() {
        SimilarPropertyRequest request = new SimilarPropertyRequest();
        request.setNearLatitude(6.6018);
        request.setNearLongitude(3.3515);
        SimilarPropertyFeatures candidate = new SimilarPropertyFeatures(
                UUID.randomUUID(), null, null, null, null, null,
                null, null, 6.6020, 3.3520, Instant.now(), Set.of()
        );

        CurrentLocationScoreCalculator.Result result =
                calculator.calculate(candidate, request);

        assertThat(result.matchLevel()).isEqualTo(LocationMatchLevel.NEARBY);
        assertThat(result.distanceMeters()).isBetween(1L, 100L);
        assertThat(result.score()).isEqualTo(5);
    }
}
