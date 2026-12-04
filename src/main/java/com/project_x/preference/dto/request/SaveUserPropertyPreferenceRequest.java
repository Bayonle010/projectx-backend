package com.project_x.preference.dto.request;

import com.project_x.listing.enums.RentPaymentFrequency;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

public record SaveUserPropertyPreferenceRequest(
        @NotNull(message = "State is required")
        UUID stateId,

        @NotNull(message = "Local government area is required")
        UUID lgaId,

        @Size(max = 150, message = "Neighbourhood must not exceed 150 characters")
        String neighbourhood,

        @NotEmpty(message = "Select at least one property type")
        Set<@NotNull(message = "Property type IDs cannot contain null values") UUID> propertyTypeIds,

        @Min(value = 0, message = "Bedroom count cannot be negative")
        Integer bedroomCount,

        @DecimalMin(value = "0", message = "Minimum rent cannot be negative")
        BigDecimal minRent,

        @DecimalMin(value = "0", message = "Maximum rent cannot be negative")
        BigDecimal maxRent,

        @NotNull(message = "Rent payment frequency is required")
        RentPaymentFrequency rentPaymentFrequency,

        Set<@NotNull(message = "Amenity IDs cannot contain null values") UUID> amenityIds
) {
}
