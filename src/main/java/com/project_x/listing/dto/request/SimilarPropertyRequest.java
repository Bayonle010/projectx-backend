package com.project_x.listing.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Optional current-location context used to order similar properties.
 * These fields affect ranking, not candidate eligibility.
 */
@Getter
@Setter
@NoArgsConstructor
public class SimilarPropertyRequest {

    private Double nearLatitude;
    private Double nearLongitude;
    private UUID nearStateId;
    private UUID nearLgaId;
}
