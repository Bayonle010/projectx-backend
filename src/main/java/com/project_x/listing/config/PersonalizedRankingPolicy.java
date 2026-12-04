package com.project_x.listing.config;

public final class PersonalizedRankingPolicy {

    public static final double LEARNED_SCORE_MULTIPLIER = 0.5;

    public static final double NEARBY_LOCATION_SCORE = 12;
    public static final double LGA_LOCATION_SCORE = 8;
    public static final double STATE_LOCATION_SCORE = 4;

    public static final double ONBOARDING_STATE_SCORE = 4;
    public static final double ONBOARDING_LGA_SCORE = 6;
    public static final double ONBOARDING_NEIGHBOURHOOD_SCORE = 4;
    public static final double ONBOARDING_PROPERTY_TYPE_SCORE = 5;
    public static final double ONBOARDING_BEDROOM_SCORE = 4;
    public static final double ONBOARDING_RENT_SCORE = 4;
    public static final double ONBOARDING_PAYMENT_FREQUENCY_SCORE = 3;
    public static final double ONBOARDING_AMENITY_SCORE = 1.5;

    private PersonalizedRankingPolicy() {
    }
}
