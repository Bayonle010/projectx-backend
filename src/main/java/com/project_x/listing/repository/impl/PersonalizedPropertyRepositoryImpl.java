package com.project_x.listing.repository.impl;

import com.project_x.interaction.config.InteractionLearningPolicy;
import com.project_x.listing.config.PersonalizedRankingPolicy;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.PersonalizedPropertyRepository;
import com.project_x.listing.repository.PropertySearchHit;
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
    private final PropertySearchSqlFilterBuilder filterBuilder;
    private final long nearbyRadiusMeters;

    public PersonalizedPropertyRepositoryImpl(
            NamedParameterJdbcTemplate jdbcTemplate,
            PropertySearchSqlFilterBuilder filterBuilder,
            @Value("${app.listing.nearby-radius-meters:25000}")
            long nearbyRadiusMeters
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.filterBuilder = filterBuilder;
        this.nearbyRadiusMeters = nearbyRadiusMeters;
    }

    @Override
    public Page<PropertySearchHit> search(
            UUID userId,
            PropertySearchFilterRequest filter,
            Pageable pageable
    ) {
        MapSqlParameterSource parameters = parameters(
                userId,
                filter,
                pageable
        );
        List<String> conditions = filterBuilder.build(filter, parameters, "l");
        String whereClause = " WHERE " + String.join(" AND ", conditions);

        // Materialize request-specific inputs once. Each eligible listing still
        // receives the original scores before sorting and applying pagination.
        String searchSql = """
                WITH user_affinities AS MATERIALIZED (
                    SELECT dimension, affinity_value,
                           score * POWER(
                               0.5,
                               GREATEST(EXTRACT(EPOCH FROM (
                                   CURRENT_TIMESTAMP - last_interaction_at
                               )), 0) / :halfLifeSeconds
                           ) AS effective_score
                    FROM user_property_affinities
                    WHERE user_id = :userId
                ), user_preference AS MATERIALIZED (
                    SELECT p.id, p.state_id, p.lga_id, LOWER(TRIM(p.neighbourhood)) AS neighbourhood,
                           p.bedroom_count, p.min_rent, p.max_rent, p.rent_payment_frequency,
                           ARRAY(SELECT t.property_type_id FROM user_preference_property_types t
                                 WHERE t.preference_id = p.id) AS property_type_ids,
                           ARRAY(SELECT a.amenity_id FROM user_preference_amenities a
                                 WHERE a.preference_id = p.id) AS amenity_ids
                    FROM user_property_preferences p
                    WHERE p.user_id = :userId
                ), request_location AS MATERIALIZED (
                    SELECT CASE WHEN :hasCoordinates THEN
                        ST_SetSRID(ST_MakePoint(:nearLongitude, :nearLatitude), 4326)::geography
                    ELSE NULL END AS point
                ), ranked_properties AS (
                    SELECT
                        l.id,
                        l.created_at,
                        %s AS location_rank,
                        %s AS distance_meters,
                        %s AS learned_score,
                        %s AS onboarding_score
                    FROM listings l
                    LEFT JOIN user_preference p ON TRUE
                    CROSS JOIN request_location request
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

        List<PropertySearchHit> hits = jdbcTemplate.query(
                searchSql,
                parameters,
                (resultSet, rowNumber) -> {
                    int locationRank = resultSet.getInt("location_rank");
                    double distance = resultSet.getDouble("distance_meters");
                    boolean distanceWasNull = resultSet.wasNull();

                    return new PropertySearchHit(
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
            PropertySearchFilterRequest filter,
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
                            request.point,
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
                            request.point
                        )
                    ELSE NULL
                END
                """;
    }

    private String learnedScoreSql() {
        // The decay calculation runs once per affinity in the CTE. EXISTS
        // preserves one contribution per learned amenity regardless of joins.
        return """
                CASE WHEN NOT EXISTS (SELECT 1 FROM user_affinities) THEN 0 ELSE COALESCE((
                    SELECT SUM(affinity.effective_score)
                    FROM user_affinities affinity
                    WHERE (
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
                ), 0) END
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
        // Preference collections are unique per preference and option. Array
        // membership keeps property-type scoring and per-amenity counts intact.
        return """
                CASE WHEN p.id IS NULL THEN 0 ELSE COALESCE(
                    CASE WHEN p.state_id = l.state_id
                        THEN :onboardingStateScore ELSE 0 END
                    + CASE WHEN p.lga_id = l.lga_id
                        THEN :onboardingLgaScore ELSE 0 END
                    + CASE WHEN p.neighbourhood IS NOT NULL
                            AND p.neighbourhood = LOWER(TRIM(l.neighbourhood))
                        THEN :onboardingNeighbourhoodScore ELSE 0 END
                    + CASE WHEN l.property_type_id = ANY(p.property_type_ids)
                        THEN :onboardingPropertyTypeScore ELSE 0 END
                    + CASE WHEN p.bedroom_count = l.bedroom_count
                            OR (p.bedroom_count = 1 AND l.bedroom_count = 0)
                        THEN :onboardingBedroomScore ELSE 0 END
                    + CASE WHEN (p.min_rent IS NOT NULL OR p.max_rent IS NOT NULL)
                            AND (p.min_rent IS NULL OR l.rent_amount >= p.min_rent)
                            AND (p.max_rent IS NULL OR l.rent_amount <= p.max_rent)
                        THEN :onboardingRentScore ELSE 0 END
                    + CASE WHEN p.rent_payment_frequency = l.rent_payment_frequency
                        THEN :onboardingPaymentFrequencyScore ELSE 0 END
                    + :onboardingAmenityScore * CASE WHEN cardinality(p.amenity_ids) = 0 THEN 0 ELSE (
                        SELECT COUNT(*)
                        FROM listing_amenities listing_amenity
                        WHERE listing_amenity.listing_id = l.id
                          AND listing_amenity.amenity_id = ANY(p.amenity_ids)
                    ) END,
                    0
                ) END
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
