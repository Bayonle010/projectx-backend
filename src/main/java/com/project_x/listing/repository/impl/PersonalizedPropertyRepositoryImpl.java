package com.project_x.listing.repository.impl;

import com.project_x.interaction.config.InteractionLearningPolicy;
import com.project_x.listing.config.PersonalizedRankingPolicy;
import com.project_x.listing.dto.request.PublicPropertyFilterRequest;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.PersonalizedPropertyRepository;
import com.project_x.listing.repository.PublicPropertySearchHit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.List;
import java.util.UUID;

@Repository
public class PersonalizedPropertyRepositoryImpl
        implements PersonalizedPropertyRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final PublicPropertySqlFilterBuilder filterBuilder;
    private final long nearbyRadiusMeters;

    public PersonalizedPropertyRepositoryImpl(
            NamedParameterJdbcTemplate jdbcTemplate,
            PublicPropertySqlFilterBuilder filterBuilder,
            @Value("${app.listing.nearby-radius-meters:25000}")
            long nearbyRadiusMeters
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.filterBuilder = filterBuilder;
        this.nearbyRadiusMeters = nearbyRadiusMeters;
    }

    @Override
    public Page<PublicPropertySearchHit> search(
            UUID userId,
            PublicPropertyFilterRequest filter,
            Pageable pageable
    ) {
        MapSqlParameterSource parameters = parameters(
                userId,
                filter,
                pageable
        );
        List<String> conditions = filterBuilder.build(filter, parameters, "l");
        String whereClause = " WHERE " + String.join(" AND ", conditions);

        String searchSql = """
                WITH ranked_properties AS (
                    SELECT
                        l.id,
                        l.created_at,
                        %s AS location_rank,
                        %s AS distance_meters,
                        %s AS learned_score,
                        %s AS onboarding_score
                    FROM listings l
                    LEFT JOIN user_property_preferences p
                        ON p.user_id = :userId
                    %s
                )
                SELECT id, location_rank, distance_meters, created_at
                FROM ranked_properties
                ORDER BY (
                    learned_score * :learnedScoreMultiplier
                    + onboarding_score
                    + CASE location_rank
                        WHEN 0 THEN :nearbyLocationScore
                        WHEN 1 THEN :lgaLocationScore
                        WHEN 2 THEN :stateLocationScore
                        ELSE 0
                      END
                ) DESC,
                location_rank ASC,
                distance_meters ASC NULLS LAST,
                created_at DESC,
                id DESC
                LIMIT :limit OFFSET :offset
                """.formatted(
                locationRankSql(),
                distanceSql(),
                learnedScoreSql(),
                onboardingScoreSql(),
                whereClause
        );

        List<PublicPropertySearchHit> hits = jdbcTemplate.query(
                searchSql,
                parameters,
                (resultSet, rowNumber) -> {
                    int locationRank = resultSet.getInt("location_rank");
                    double distance = resultSet.getDouble("distance_meters");
                    boolean distanceWasNull = resultSet.wasNull();

                    return new PublicPropertySearchHit(
                            resultSet.getObject("id", UUID.class),
                            distanceWasNull ? null : Math.round(distance),
                            toMatchLevel(locationRank)
                    );
                }
        );

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM listings l" + whereClause,
                parameters,
                Long.class
        );

        return new PageImpl<>(
                hits,
                pageable,
                total == null ? 0 : total
        );
    }

    private MapSqlParameterSource parameters(
            UUID userId,
            PublicPropertyFilterRequest filter,
            Pageable pageable
    ) {
        boolean hasCoordinates = filter.getNearLatitude() != null;

        return new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("hasCoordinates", hasCoordinates)
                .addValue("nearLatitude", filter.getNearLatitude(), Types.DOUBLE)
                .addValue("nearLongitude", filter.getNearLongitude(), Types.DOUBLE)
                .addValue("hasNearState", filter.getNearStateId() != null)
                .addValue("hasNearLga", filter.getNearLgaId() != null)
                .addValue("nearStateId", filter.getNearStateId(), Types.OTHER)
                .addValue("nearLgaId", filter.getNearLgaId(), Types.OTHER)
                .addValue("nearbyRadiusMeters", nearbyRadiusMeters)
                .addValue("halfLifeSeconds", InteractionLearningPolicy.halfLifeSeconds())
                .addValue("learnedScoreMultiplier", PersonalizedRankingPolicy.LEARNED_SCORE_MULTIPLIER)
                .addValue("nearbyLocationScore", PersonalizedRankingPolicy.NEARBY_LOCATION_SCORE)
                .addValue("lgaLocationScore", PersonalizedRankingPolicy.LGA_LOCATION_SCORE)
                .addValue("stateLocationScore", PersonalizedRankingPolicy.STATE_LOCATION_SCORE)
                .addValue("onboardingStateScore", PersonalizedRankingPolicy.ONBOARDING_STATE_SCORE)
                .addValue("onboardingLgaScore", PersonalizedRankingPolicy.ONBOARDING_LGA_SCORE)
                .addValue("onboardingNeighbourhoodScore", PersonalizedRankingPolicy.ONBOARDING_NEIGHBOURHOOD_SCORE)
                .addValue("onboardingPropertyTypeScore", PersonalizedRankingPolicy.ONBOARDING_PROPERTY_TYPE_SCORE)
                .addValue("onboardingBedroomScore", PersonalizedRankingPolicy.ONBOARDING_BEDROOM_SCORE)
                .addValue("onboardingRentScore", PersonalizedRankingPolicy.ONBOARDING_RENT_SCORE)
                .addValue("onboardingPaymentFrequencyScore", PersonalizedRankingPolicy.ONBOARDING_PAYMENT_FREQUENCY_SCORE)
                .addValue("onboardingAmenityScore", PersonalizedRankingPolicy.ONBOARDING_AMENITY_SCORE)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
    }

    private String locationRankSql() {
        return """
                CASE
                    WHEN :hasCoordinates AND l.location IS NOT NULL AND
                        ST_DWithin(
                            l.location,
                            ST_SetSRID(
                                ST_MakePoint(:nearLongitude, :nearLatitude),
                                4326
                            )::geography,
                            :nearbyRadiusMeters
                        ) THEN 0
                    WHEN :hasNearLga AND l.lga_id = :nearLgaId THEN 1
                    WHEN :hasNearState AND l.state_id = :nearStateId THEN 2
                    ELSE 3
                END
                """;
    }

    private String distanceSql() {
        return """
                CASE
                    WHEN :hasCoordinates AND l.location IS NOT NULL THEN
                        ST_Distance(
                            l.location,
                            ST_SetSRID(
                                ST_MakePoint(:nearLongitude, :nearLatitude),
                                4326
                            )::geography
                        )
                    ELSE NULL
                END
                """;
    }

    private String learnedScoreSql() {
        return """
                COALESCE((
                    SELECT SUM(
                        affinity.score * POWER(
                            0.5,
                            GREATEST(
                                EXTRACT(EPOCH FROM (
                                    CURRENT_TIMESTAMP
                                    - affinity.last_interaction_at
                                )),
                                0
                            ) / :halfLifeSeconds
                        )
                    )
                    FROM user_property_affinities affinity
                    WHERE affinity.user_id = :userId
                      AND (
                        (affinity.dimension = 'STATE'
                            AND affinity.affinity_value = CAST(l.state_id AS TEXT))
                        OR (affinity.dimension = 'LGA'
                            AND affinity.affinity_value = CAST(l.lga_id AS TEXT))
                        OR (affinity.dimension = 'NEIGHBOURHOOD'
                            AND affinity.affinity_value = LOWER(TRIM(l.neighbourhood)))
                        OR (affinity.dimension = 'PROPERTY_TYPE'
                            AND affinity.affinity_value = CAST(l.property_type_id AS TEXT))
                        OR (affinity.dimension = 'BEDROOM_COUNT'
                            AND affinity.affinity_value = CAST(l.bedroom_count AS TEXT))
                        OR (affinity.dimension = 'RENT_PAYMENT_FREQUENCY'
                            AND affinity.affinity_value = l.rent_payment_frequency)
                        OR (affinity.dimension = 'RENT_BAND'
                            AND l.rent_amount IS NOT NULL
                            AND affinity.affinity_value = %s)
                        OR (affinity.dimension = 'AMENITY'
                            AND EXISTS (
                                SELECT 1
                                FROM listing_amenities listing_amenity
                                WHERE listing_amenity.listing_id = l.id
                                  AND CAST(listing_amenity.amenity_id AS TEXT)
                                      = affinity.affinity_value
                            ))
                      )
                ), 0)
                """.formatted(rentBandSql());
    }

    private String rentBandSql() {
        return """
                CASE
                    WHEN l.rent_amount < 500000 THEN 'BELOW_500_THOUSAND'
                    WHEN l.rent_amount < 1000000 THEN 'FROM_500_THOUSAND_TO_1_MILLION'
                    WHEN l.rent_amount < 2000000 THEN 'FROM_1_MILLION_TO_2_MILLION'
                    WHEN l.rent_amount < 5000000 THEN 'FROM_2_MILLION_TO_5_MILLION'
                    WHEN l.rent_amount < 10000000 THEN 'FROM_5_MILLION_TO_10_MILLION'
                    ELSE 'ABOVE_10_MILLION'
                END
                """;
    }

    private String onboardingScoreSql() {
        return """
                COALESCE(
                    CASE WHEN p.state_id = l.state_id
                        THEN :onboardingStateScore ELSE 0 END
                    + CASE WHEN p.lga_id = l.lga_id
                        THEN :onboardingLgaScore ELSE 0 END
                    + CASE WHEN p.neighbourhood IS NOT NULL
                            AND LOWER(TRIM(p.neighbourhood)) = LOWER(TRIM(l.neighbourhood))
                        THEN :onboardingNeighbourhoodScore ELSE 0 END
                    + CASE WHEN EXISTS (
                            SELECT 1
                            FROM user_preference_property_types preferred_type
                            WHERE preferred_type.preference_id = p.id
                              AND preferred_type.property_type_id = l.property_type_id
                        ) THEN :onboardingPropertyTypeScore ELSE 0 END
                    + CASE WHEN p.bedroom_count = l.bedroom_count
                            OR (p.bedroom_count = 1 AND l.bedroom_count = 0)
                        THEN :onboardingBedroomScore ELSE 0 END
                    + CASE WHEN (p.min_rent IS NOT NULL OR p.max_rent IS NOT NULL)
                            AND (p.min_rent IS NULL OR l.rent_amount >= p.min_rent)
                            AND (p.max_rent IS NULL OR l.rent_amount <= p.max_rent)
                        THEN :onboardingRentScore ELSE 0 END
                    + CASE WHEN p.rent_payment_frequency = l.rent_payment_frequency
                        THEN :onboardingPaymentFrequencyScore ELSE 0 END
                    + :onboardingAmenityScore * (
                        SELECT COUNT(*)
                        FROM user_preference_amenities preferred_amenity
                        JOIN listing_amenities listing_amenity
                          ON listing_amenity.amenity_id = preferred_amenity.amenity_id
                        WHERE preferred_amenity.preference_id = p.id
                          AND listing_amenity.listing_id = l.id
                    ),
                    0
                )
                """;
    }

    private LocationMatchLevel toMatchLevel(int rank) {
        return switch (rank) {
            case 0 -> LocationMatchLevel.NEARBY;
            case 1 -> LocationMatchLevel.LGA;
            case 2 -> LocationMatchLevel.STATE;
            default -> LocationMatchLevel.NATIONWIDE;
        };
    }
}
