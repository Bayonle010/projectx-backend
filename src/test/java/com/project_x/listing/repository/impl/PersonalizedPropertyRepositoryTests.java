package com.project_x.listing.repository.impl;

import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PersonalizedPropertyRepositoryTests {

    @Test
    void retainsRankingWeightsFiltersAndPaginationWhenPrecomputingUserContext() {
        NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class)))
                .thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class)))
                .thenReturn(42L);
        PersonalizedPropertyRepositoryImpl repository = new PersonalizedPropertyRepositoryImpl(
                jdbc, new PropertySearchSqlFilterBuilder(), 25_000);
        PropertySearchFilterRequest filter = new PropertySearchFilterRequest();
        UUID userId = UUID.randomUUID();
        filter.setStateId(UUID.randomUUID());
        filter.setBedroomCounts(Set.of(1, 5));
        filter.setNearLatitude(6.6);
        filter.setNearLongitude(3.35);

        var page = repository.search(userId, filter, PageRequest.of(1, 20));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).query(sql.capture(), params.capture(), any(RowMapper.class));
        String query = sql.getValue().replaceAll("\\s+", " ");
        assertThat(query)
                .contains("user_affinities AS MATERIALIZED", "user_preference AS MATERIALIZED", "request_location AS MATERIALIZED")
                .contains("SUM(affinity.effective_score)", "l.property_type_id = ANY(p.property_type_ids)",
                        "listing_amenity.amenity_id = ANY(p.amenity_ids)")
                .contains("p.bedroom_count = 1 AND l.bedroom_count = 0")
                .contains("WHERE l.status = 'PUBLISHED' AND l.state_id = :stateId")
                .contains("learned_score * :learnedScoreMultiplier + onboarding_score + CASE location_rank")
                .contains("location_rank ASC, distance_meters ASC NULLS LAST, created_at DESC, id DESC LIMIT :limit OFFSET :offset");
        assertThat(query.split("POWER\\(", -1)).hasSize(2);
        assertThat(query.split("ST_MakePoint\\(", -1)).hasSize(2);
        MapSqlParameterSource values = (MapSqlParameterSource) params.getValue();
        assertThat(values.getValue("userId")).isEqualTo(userId);
        assertThat(values.getValue("learnedScoreMultiplier")).isEqualTo(0.5);
        assertThat(values.getValue("nearbyLocationScore")).isEqualTo(12.0);
        assertThat(values.getValue("lgaLocationScore")).isEqualTo(8.0);
        assertThat(values.getValue("stateLocationScore")).isEqualTo(4.0);
        assertThat(values.getValue("bedroomCounts")).isEqualTo(Set.of(0, 1));
        assertThat(values.getValue("bedroomCountsPlus")).isEqualTo(5);
        assertThat(values.getValue("limit")).isEqualTo(20);
        assertThat(values.getValue("offset")).isEqualTo(20L);
        assertThat(page.getTotalElements()).isEqualTo(42);
    }
}
