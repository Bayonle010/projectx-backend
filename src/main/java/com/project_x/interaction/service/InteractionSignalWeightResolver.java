package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import org.springframework.stereotype.Component;

import static com.project_x.interaction.config.InteractionLearningPolicy.BOOKMARKED_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.BOOKMARK_REMOVED_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.CONTACT_OWNER_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.REVIEW_RATING_POINT_WEIGHT;
import static com.project_x.interaction.config.InteractionLearningPolicy.VIEW_DETAILS_WEIGHT;

@Component
public class InteractionSignalWeightResolver {

    private static final int NEUTRAL_REVIEW_RATING = 3;

    public double resolve(InteractionEventMessage event) {
        return switch (event.interactionType()) {
            case VIEW_DETAILS -> VIEW_DETAILS_WEIGHT;
            case BOOKMARKED -> BOOKMARKED_WEIGHT;
            case BOOKMARK_REMOVED -> BOOKMARK_REMOVED_WEIGHT;
            case CONTACT_OWNER -> CONTACT_OWNER_WEIGHT;
            case REVIEW_RATING_CHANGED -> reviewRatingDelta(event);
        };
    }

    private double reviewRatingDelta(InteractionEventMessage event) {
        int previousRating = rating(event, "previousOverallRating");
        int currentRating = rating(event, "currentOverallRating");

        return (ratingSignal(currentRating) - ratingSignal(previousRating))
                * REVIEW_RATING_POINT_WEIGHT;
    }

    private int ratingSignal(int rating) {
        return rating == 0 ? 0 : rating - NEUTRAL_REVIEW_RATING;
    }

    private int rating(InteractionEventMessage event, String key) {
        Object value = event.metadata().get(key);
        if (!(value instanceof Number number)) {
            return 0;
        }

        int rating = number.intValue();
        return rating >= 1 && rating <= 5 ? rating : 0;
    }
}
