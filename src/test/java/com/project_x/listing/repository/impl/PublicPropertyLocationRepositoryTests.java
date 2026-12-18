package com.project_x.listing.repository.impl;

import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PublicPropertyLocationRepositoryTests {

    @Test
    void ordinaryBrowsingUsesPublishedFilterAndRecentFirstOrderWithoutSpatialQueries() {
        NamedParameterJdbcTemplate jdbc = mock(NamedParameterJdbcTemplate.class);
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), any(SqlParameterSource.class), eq(Long.class))).thenReturn(0L);
        PublicPropertyLocationRepositoryImpl repository = new PublicPropertyLocationRepositoryImpl(
                jdbc, 25_000, new PropertySearchSqlFilterBuilder());
        PropertySearchFilterRequest filter = new PropertySearchFilterRequest();
        filter.setBedroomCounts(Set.of(0));

        repository.search(filter, PageRequest.of(0, 20));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<SqlParameterSource> params = ArgumentCaptor.forClass(SqlParameterSource.class);
        verify(jdbc).query(sql.capture(), params.capture(), any(RowMapper.class));
        assertThat(sql.getValue()).contains("l.status = 'PUBLISHED'", "l.bedroom_count IN (:bedroomCounts)",
                        "ORDER BY l.created_at DESC, l.id DESC LIMIT :limit OFFSET :offset")
                .doesNotContain("ST_Distance", "ST_DWithin");
        assertThat(params.getValue().getValue("bedroomCounts")).isEqualTo(Set.of(0));
    }
}
