package com.project_x.interaction.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

class AffinityScoreCalculatorTests {

    private final AffinityScoreCalculator calculator =
            new AffinityScoreCalculator();

    @Test
    void decaysExistingScoreBeforeApplyingNewerSignal() {
        Instant previous = Instant.parse("2026-01-01T00:00:00Z");
        Instant current = previous.plus(30, ChronoUnit.DAYS);

        AffinityScoreCalculator.Result result = calculator.apply(
                20,
                previous,
                5,
                current
        );

        assertThat(result.score()).isEqualTo(15);
        assertThat(result.lastInteractionAt()).isEqualTo(current);
    }

    @Test
    void decaysOnlyDelayedSignalWhenEventArrivesOutOfOrder() {
        Instant latest = Instant.parse("2026-02-01T00:00:00Z");
        Instant delayed = latest.minus(30, ChronoUnit.DAYS);

        AffinityScoreCalculator.Result result = calculator.apply(
                20,
                latest,
                8,
                delayed
        );

        assertThat(result.score()).isEqualTo(24);
        assertThat(result.lastInteractionAt()).isEqualTo(latest);
    }

    @Test
    void scoreCannotExceedConfiguredLimits() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        assertThat(calculator.apply(99, now, 8, now).score())
                .isEqualTo(100);
        assertThat(calculator.apply(-99, now, -8, now).score())
                .isEqualTo(-100);
    }
}
