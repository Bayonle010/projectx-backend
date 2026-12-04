package com.project_x.listing.repository.impl;

import com.project_x.listing.dto.request.PublicPropertyFilterRequest;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.PublicPropertyLocationRepository;
import com.project_x.listing.repository.PublicPropertySearchHit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.sql.Types;

@Repository
public class PublicPropertyLocationRepositoryImpl
        implements PublicPropertyLocationRepository {

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final long nearbyRadiusMeters;
    private final PublicPropertySqlFilterBuilder filterBuilder;

    public PublicPropertyLocationRepositoryImpl(
            NamedParameterJdbcTemplate jdbcTemplate,
            @Value("${app.listing.nearby-radius-meters:25000}") long nearbyRadiusMeters,
            PublicPropertySqlFilterBuilder filterBuilder
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.nearbyRadiusMeters = nearbyRadiusMeters;
        this.filterBuilder = filterBuilder;
    }

    @Override
    public Page<PublicPropertySearchHit> search(
            PublicPropertyFilterRequest filter,
            Pageable pageable
    ) {
        MapSqlParameterSource parameters = new MapSqlParameterSource();
        List<String> conditions = filterBuilder.build(filter, parameters, "l");
        String whereClause = " WHERE " + String.join(" AND ", conditions);
        boolean hasCoordinates = filter.getNearLatitude() != null;

        parameters.addValue("hasCoordinates", hasCoordinates);
        parameters.addValue("nearLatitude", filter.getNearLatitude(), Types.DOUBLE);
        parameters.addValue("nearLongitude", filter.getNearLongitude(), Types.DOUBLE);
        parameters.addValue("hasNearState", filter.getNearStateId() != null);
        parameters.addValue("hasNearLga", filter.getNearLgaId() != null);
        parameters.addValue("nearStateId", filter.getNearStateId(), Types.OTHER);
        parameters.addValue("nearLgaId", filter.getNearLgaId(), Types.OTHER);
        parameters.addValue("nearbyRadiusMeters", nearbyRadiusMeters);
        parameters.addValue("limit", pageable.getPageSize());
        parameters.addValue("offset", pageable.getOffset());

        String locationRank = """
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

        String distance = """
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

        String searchSql = "SELECT l.id, " + locationRank + " AS location_rank, "
                + distance + " AS distance_meters FROM listings l"
                + whereClause
                + " ORDER BY location_rank ASC, distance_meters ASC NULLS LAST, "
                + "l.created_at DESC, l.id DESC LIMIT :limit OFFSET :offset";

        List<PublicPropertySearchHit> hits = jdbcTemplate.query(
                searchSql,
                parameters,
                (resultSet, rowNumber) -> {
                    int rank = resultSet.getInt("location_rank");
                    double rawDistance = resultSet.getDouble("distance_meters");
                    Long roundedDistance = resultSet.wasNull()
                            ? null
                            : Math.round(rawDistance);

                    return new PublicPropertySearchHit(
                            resultSet.getObject("id", java.util.UUID.class),
                            roundedDistance,
                            toMatchLevel(rank)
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

    private LocationMatchLevel toMatchLevel(int rank) {
        return switch (rank) {
            case 0 -> LocationMatchLevel.NEARBY;
            case 1 -> LocationMatchLevel.LGA;
            case 2 -> LocationMatchLevel.STATE;
            default -> LocationMatchLevel.NATIONWIDE;
        };
    }

}
