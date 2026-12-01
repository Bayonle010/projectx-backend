package com.project_x.preference.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.project_x.listing.enums.RentPaymentFrequency;
import com.project_x.user.enums.PreferenceOnboardingStatus;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record UserPropertyPreferenceResponse(
        PreferenceOnboardingStatus onboardingStatus,
        UUID stateId,
        String stateName,
        UUID lgaId,
        String lgaName,
        String neighbourhood,
        List<PreferenceOptionResponse> propertyTypes,
        Integer bedroomCount,
        BigDecimal minRent,
        BigDecimal maxRent,
        RentPaymentFrequency rentPaymentFrequency,
        List<PreferenceOptionResponse> amenities,
        Instant createdAt,
        Instant updatedAt
) {
}
