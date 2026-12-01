package com.project_x.savedproperty.dto;

import com.project_x.listing.dto.response.PublicPropertyResponse;
import lombok.Builder;

import java.time.Instant;
import java.util.UUID;

@Builder
public record SavedPropertyResponse(
        UUID savedPropertyId,
        Instant savedAt,
        PublicPropertyResponse property
) {
}
