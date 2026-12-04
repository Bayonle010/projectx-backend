package com.project_x.listing.service;

import com.project_x.listing.config.SimilarPropertyRankingPolicy;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.listing.enums.LocationMatchLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Measures how well a similar-property candidate matches the user's current
 * location context.
 *
 * <p>The calculator contributes a small location boost to the overall ranking;
 * it does not exclude candidates. Matching is evaluated in this order:
 * nearby coordinates, LGA, state, then nationwide. Consequently, a property
 * outside the nearby radius can still receive an LGA or state match.</p>
 */
@Component
public class CurrentLocationScoreCalculator {

    /** Mean Earth radius used by the Haversine distance calculation. */
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    /** Maximum coordinate distance that qualifies as a nearby match. */
    private final long nearbyRadiusMeters;

    /**
     * @param nearbyRadiusMeters configurable nearby boundary in metres
     */
    public CurrentLocationScoreCalculator(
            @Value("${app.listing.nearby-radius-meters:25000}")
            long nearbyRadiusMeters
    ) {
        this.nearbyRadiusMeters = nearbyRadiusMeters;
    }

    /**
     * Calculates the candidate's location contribution to similarity ranking.
     *
     * <p>When both coordinate pairs are available, the returned result includes
     * their distance even if the property falls back to an LGA, state, or
     * nationwide match. If the request has no location context, all result
     * metadata is absent and the score is zero.</p>
     *
     * @param candidate lightweight candidate fields required for ranking
     * @param request the user's coordinates and resolved state/LGA context
     * @return ranking score and location metadata for the response
     */
    public Result calculate(
            SimilarPropertyFeatures candidate,
            SimilarPropertyRequest request
    ) {
        boolean hasContext = request.getNearLatitude() != null
                || request.getNearStateId() != null
                || request.getNearLgaId() != null;
        if (!hasContext) {
            return new Result(0, null, null);
        }

        Long distanceMeters = distanceMeters(candidate, request);
        if (distanceMeters != null && distanceMeters <= nearbyRadiusMeters) {
            return new Result(
                    SimilarPropertyRankingPolicy.CURRENT_NEARBY_SCORE,
                    distanceMeters,
                    LocationMatchLevel.NEARBY
            );
        }
        if (request.getNearLgaId() != null
                && request.getNearLgaId().equals(candidate.lgaId())) {
            return new Result(
                    SimilarPropertyRankingPolicy.CURRENT_LGA_SCORE,
                    distanceMeters,
                    LocationMatchLevel.LGA
            );
        }
        if (request.getNearStateId() != null
                && request.getNearStateId().equals(candidate.stateId())) {
            return new Result(
                    SimilarPropertyRankingPolicy.CURRENT_STATE_SCORE,
                    distanceMeters,
                    LocationMatchLevel.STATE
            );
        }
        return new Result(0, distanceMeters, LocationMatchLevel.NATIONWIDE);
    }

    /**
     * Calculates the great-circle distance between the request and candidate
     * coordinates with the Haversine formula.
     *
     * @return rounded distance in metres, or {@code null} when either complete
     * coordinate pair is unavailable
     */
    private Long distanceMeters(
            SimilarPropertyFeatures candidate,
            SimilarPropertyRequest request
    ) {
        if (request.getNearLatitude() == null
                || request.getNearLongitude() == null
                || candidate.latitude() == null
                || candidate.longitude() == null) {
            return null;
        }

        double latitudeDelta = Math.toRadians(candidate.latitude() - request.getNearLatitude());
        double longitudeDelta = Math.toRadians(
                candidate.longitude() - request.getNearLongitude()
        );
        double originLatitude = Math.toRadians(request.getNearLatitude());
        double candidateLatitude = Math.toRadians(candidate.latitude());

        double haversine = Math.pow(Math.sin(latitudeDelta / 2), 2)
                + Math.cos(originLatitude)
                * Math.cos(candidateLatitude)
                * Math.pow(Math.sin(longitudeDelta / 2), 2);
        haversine = Math.max(0, Math.min(1, haversine));
        double angularDistance = 2 * Math.atan2(
                Math.sqrt(haversine),
                Math.sqrt(1 - haversine)
        );
        return Math.round(EARTH_RADIUS_METERS * angularDistance);
    }

    /**
     * @param score additive location boost used during ranking
     * @param distanceMeters coordinate distance, when calculable
     * @param matchLevel strongest applicable location match, or {@code null}
     *                   when the request supplied no location context
     */
    public record Result(
            double score,
            Long distanceMeters,
            LocationMatchLevel matchLevel
    ) {
    }
}
