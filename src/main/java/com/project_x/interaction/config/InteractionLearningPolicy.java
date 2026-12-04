package com.project_x.interaction.config;

public final class InteractionLearningPolicy {

    public static final double HALF_LIFE_DAYS = 30;
    public static final double MAXIMUM_ABSOLUTE_SCORE = 100;

    public static final double VIEW_DETAILS_WEIGHT = 1;
    public static final double BOOKMARKED_WEIGHT = 5;
    public static final double BOOKMARK_REMOVED_WEIGHT = -3;
    public static final double CONTACT_OWNER_WEIGHT = 8;
    public static final double REVIEW_RATING_POINT_WEIGHT = 2;

    public static final int DAILY_VIEW_RETENTION_DAYS = 2;
    public static final String DAILY_VIEW_CLEANUP_CRON = "0 15 3 * * *";

    private static final double SECONDS_PER_DAY = 24 * 60 * 60;

    private InteractionLearningPolicy() {
    }

    public static double halfLifeSeconds() {
        return HALF_LIFE_DAYS * SECONDS_PER_DAY;
    }
}
