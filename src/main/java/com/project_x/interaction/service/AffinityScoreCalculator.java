package com.project_x.interaction.service;

import com.project_x.interaction.config.InteractionLearningPolicy;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class AffinityScoreCalculator {

    public Result apply(
            double existingScore,
            Instant lastInteractionAt,
            double scoreDelta,
            Instant occurredAt
    ) {
        if (!occurredAt.isBefore(lastInteractionAt)) {
            double decayedScore = existingScore * decayFactor(lastInteractionAt, occurredAt);
            return new Result(clamp(decayedScore + scoreDelta), occurredAt);
        }

        double decayedDelta = scoreDelta * decayFactor(
                occurredAt,
                lastInteractionAt
        );
        return new Result(clamp(existingScore + decayedDelta), lastInteractionAt);
    }

    private double decayFactor(Instant earlier, Instant later) {
        double elapsedSeconds = Duration.between(earlier, later).toMillis()
                / 1_000D;
        return Math.pow(
                0.5,
                elapsedSeconds / InteractionLearningPolicy.halfLifeSeconds()
        );
    }

    private double clamp(double score) {
        double limit = InteractionLearningPolicy.MAXIMUM_ABSOLUTE_SCORE;
        return Math.max(-limit, Math.min(limit, score));
    }

    public record Result(
            double score,
            Instant lastInteractionAt
    ) {
    }
}
