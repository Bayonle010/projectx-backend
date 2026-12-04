package com.project_x.listing.repository.impl;

import com.project_x.listing.config.SimilarPropertyRankingPolicy;
import com.project_x.listing.repository.SimilarPropertyRepository;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/**
 * Builds a scalable candidate pool in three bounded tiers: same LGA, same
 * state, and nationwide. This prevents similarity scoring from loading every
 * published property as the listings table grows.
 */
@Repository
public class SimilarPropertyRepositoryImpl
        implements SimilarPropertyRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public SimilarPropertyRepositoryImpl(
            NamedParameterJdbcTemplate jdbcTemplate
    ) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<UUID> findCandidateIds(UUID sourcePropertyId) {
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("sourcePropertyId", sourcePropertyId)
                .addValue(
                        "limit",
                        SimilarPropertyRankingPolicy.CANDIDATES_PER_LOCATION_TIER
                );

        // Preserve tier order while removing candidates returned by two tiers.
        LinkedHashSet<UUID> candidateIds = new LinkedHashSet<>();
        candidateIds.addAll(query(sameLgaSql(), parameters));
        candidateIds.addAll(query(sameStateSql(), parameters));
        candidateIds.addAll(query(nationwideSql(), parameters));

        return List.copyOf(candidateIds);
    }

    private List<UUID> query(
            String sql,
            MapSqlParameterSource parameters
    ) {
        return jdbcTemplate.query(
                sql,
                parameters,
                (resultSet, rowNumber) ->
                        resultSet.getObject("id", UUID.class)
        );
    }

    private String sameLgaSql() {
        return candidateSql("candidate.lga_id = source.lga_id");
    }

    private String sameStateSql() {
        return candidateSql("""
                candidate.state_id = source.state_id
                AND candidate.lga_id IS DISTINCT FROM source.lga_id
                """);
    }

    private String nationwideSql() {
        // Keep the broadest tier relevant before Java applies the full score.
        return candidateSql("""
                candidate.state_id IS DISTINCT FROM source.state_id
                AND (
                    candidate.property_type_id = source.property_type_id
                    OR ABS(
                        candidate.bedroom_count - source.bedroom_count
                    ) <= 1
                    OR (
                        source.property_type_id IS NULL
                        AND source.bedroom_count IS NULL
                    )
                )
                """);
    }

    /**
     * Builds the SQL shared by the LGA, state and nationwide candidate tiers.
     * It keeps only published listings, excludes the source property, prioritizes
     * matching property types and bedroom counts, then newer records, and caps
     * the result before detailed Java scoring. The location condition is supplied
     * only by this repository's fixed methods and never from request input.
     */
    private String candidateSql(String locationCondition) {
        return """
                SELECT candidate.id
                FROM listings candidate
                JOIN listings source ON source.id = :sourcePropertyId
                WHERE source.status = 'PUBLISHED'
                  AND candidate.status = 'PUBLISHED'
                  AND candidate.id <> source.id
                  AND %s
                ORDER BY
                    CASE WHEN candidate.property_type_id
                            = source.property_type_id
                        THEN 0 ELSE 1 END,
                    ABS(candidate.bedroom_count - source.bedroom_count)
                        ASC NULLS LAST,
                    candidate.created_at DESC,
                    candidate.id DESC
                LIMIT :limit
                """.formatted(locationCondition);
    }
}
