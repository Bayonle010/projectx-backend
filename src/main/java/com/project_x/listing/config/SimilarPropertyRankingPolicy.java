package com.project_x.listing.config;

/**
 * Central scoring policy for similar-property suggestions.
 *
 * <p>Base similarity can contribute at most 100 points. Personal preference
 * and current-location signals are intentionally capped so they can reorder
 * genuinely similar properties without making unrelated properties win.</p>
 */
public final class SimilarPropertyRankingPolicy {

    // Bound database work before the more detailed Java scoring stage.
    public static final int CANDIDATES_PER_LOCATION_TIER = 200;
    public static final int RESULT_LIMIT = 8;

    // Objective similarity weights; their maximum combined score is 100.
    public static final double SAME_PROPERTY_TYPE_SCORE = 25;
    public static final double SAME_LGA_SCORE = 25;
    public static final double SAME_STATE_SCORE = 12;
    public static final double EXACT_BEDROOM_SCORE = 15;
    public static final double NEAR_BEDROOM_SCORE = 8;
    public static final double RENT_WITHIN_TEN_PERCENT_SCORE = 15;
    public static final double RENT_WITHIN_TWENTY_FIVE_PERCENT_SCORE = 10;
    public static final double RENT_WITHIN_FIFTY_PERCENT_SCORE = 5;
    public static final double SAME_PAYMENT_FREQUENCY_SCORE = 5;
    public static final double AMENITY_SCORE = 15;

    // Authenticated-user preference weights and safety caps.
    public static final double MAX_PERSONAL_PREFERENCE_BOOST = 20;
    public static final double LEARNED_PREFERENCE_MULTIPLIER = 0.5;
    public static final double MAX_ONBOARDING_BOOST = 10;
    public static final double ONBOARDING_STATE_SCORE = 2;
    public static final double ONBOARDING_LGA_SCORE = 3;
    public static final double ONBOARDING_NEIGHBOURHOOD_SCORE = 2;
    public static final double ONBOARDING_PROPERTY_TYPE_SCORE = 3;
    public static final double ONBOARDING_BEDROOM_SCORE = 2;
    public static final double ONBOARDING_RENT_SCORE = 2;
    public static final double ONBOARDING_PAYMENT_FREQUENCY_SCORE = 1.5;
    public static final double ONBOARDING_AMENITY_SCORE = 2;

    // Current-location boosts are deliberately smaller than base similarity.
    public static final double CURRENT_NEARBY_SCORE = 5;
    public static final double CURRENT_LGA_SCORE = 3;
    public static final double CURRENT_STATE_SCORE = 1.5;

    private SimilarPropertyRankingPolicy() {
    }
}
