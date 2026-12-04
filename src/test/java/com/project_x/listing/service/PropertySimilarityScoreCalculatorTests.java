package com.project_x.listing.service;

import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.listing.enums.RentPaymentFrequency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PropertySimilarityScoreCalculatorTests {

    private final PropertySimilarityScoreCalculator calculator =
            new PropertySimilarityScoreCalculator();

    @Test
    void identicalPropertyFeaturesReceiveTheMaximumBaseScore() {
        SimilarPropertyFeatures source = listing(
                BigDecimal.valueOf(1_200_000),
                RentPaymentFrequency.ANNUALLY
        );
        SimilarPropertyFeatures candidate = matchingListing(
                source,
                BigDecimal.valueOf(1_200_000),
                RentPaymentFrequency.ANNUALLY
        );

        assertThat(calculator.calculate(source, candidate)).isEqualTo(100);
    }

    @Test
    void rentIsComparedUsingItsAnnualEquivalent() {
        SimilarPropertyFeatures source = listing(
                BigDecimal.valueOf(100_000),
                RentPaymentFrequency.MONTHLY
        );
        SimilarPropertyFeatures candidate = matchingListing(
                source,
                BigDecimal.valueOf(1_200_000),
                RentPaymentFrequency.ANNUALLY
        );

        // Everything matches, including annual rent, except payment frequency.
        assertThat(calculator.calculate(source, candidate)).isEqualTo(95);
    }

    private SimilarPropertyFeatures listing(
            BigDecimal rent,
            RentPaymentFrequency frequency
    ) {
        return new SimilarPropertyFeatures(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "Ikeja", UUID.randomUUID(), 3, rent, frequency,
                null, null, Instant.now(),
                Set.of(UUID.randomUUID(), UUID.randomUUID())
        );
    }

    private SimilarPropertyFeatures matchingListing(
            SimilarPropertyFeatures source,
            BigDecimal rent,
            RentPaymentFrequency frequency
    ) {
        return new SimilarPropertyFeatures(
                UUID.randomUUID(), source.stateId(), source.lgaId(),
                source.neighbourhood(), source.propertyTypeId(),
                source.bedroomCount(), rent, frequency, null, null,
                Instant.now(), source.amenityIds()
        );
    }
}
