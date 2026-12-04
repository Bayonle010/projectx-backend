package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.enums.InteractionType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static com.project_x.interaction.config.InteractionLearningPolicy.BOOKMARKED_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.BOOKMARK_REMOVED_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.CONTACT_OWNER_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.VIEW_DETAILS_WEIGHT;

class InteractionSignalWeightResolverTests {

    private final InteractionSignalWeightResolver resolver =
            new InteractionSignalWeightResolver();

    @Test
    void reviewUpdatesApplyOnlyTheChangeInRatingSignal() {
        assertThat(resolver.resolve(reviewEvent(3, 5))).isEqualTo(4);
        assertThat(resolver.resolve(reviewEvent(5, null))).isEqualTo(-4);
        assertThat(resolver.resolve(reviewEvent(null, 2))).isEqualTo(-2);
    }

    @Test
    void strongerActionsHaveConfiguredWeights() {
        assertThat(resolver.resolve(event(InteractionType.VIEW_DETAILS)))
                .isEqualTo(VIEW_DETAILS_WEIGHT);
        assertThat(resolver.resolve(event(InteractionType.BOOKMARKED)))
                .isEqualTo(BOOKMARKED_WEIGHT);
        assertThat(resolver.resolve(event(InteractionType.BOOKMARK_REMOVED)))
                .isEqualTo(BOOKMARK_REMOVED_WEIGHT);
        assertThat(resolver.resolve(event(InteractionType.CONTACT_OWNER)))
                .isEqualTo(CONTACT_OWNER_WEIGHT);
    }

    private InteractionEventMessage reviewEvent(
            Integer previous,
            Integer current
    ) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("previousOverallRating", previous);
        metadata.put("currentOverallRating", current);

        return new InteractionEventMessage(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                InteractionType.REVIEW_RATING_CHANGED,
                Instant.now(),
                metadata
        );
    }

    private InteractionEventMessage event(InteractionType interactionType) {
        return new InteractionEventMessage(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                interactionType,
                Instant.now(),
                Map.of()
        );
    }
}
