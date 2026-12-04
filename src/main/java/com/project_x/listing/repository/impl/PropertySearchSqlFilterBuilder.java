package com.project_x.listing.repository.impl;

import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class PropertySearchSqlFilterBuilder {

    private static final int BEDROOM_PLUS_THRESHOLD = 5;
    private static final int BATHROOM_PLUS_THRESHOLD = 5;
    private static final int TOILET_PLUS_THRESHOLD = 4;

    public List<String> build(
            PropertySearchFilterRequest filter,
            MapSqlParameterSource parameters,
            String listingAlias
    ) {
        List<String> conditions = new ArrayList<>();
        conditions.add(listingAlias + ".status = 'PUBLISHED'");

        addEqualCondition(conditions, parameters, listingAlias + ".state_id", "stateId", filter.getStateId());
        addEqualCondition(conditions, parameters, listingAlias + ".lga_id", "lgaId", filter.getLgaId());

        if (hasText(filter.getNeighbourhood())) {
            conditions.add("LOWER(" + listingAlias + ".neighbourhood) LIKE :neighbourhood ESCAPE '!'");
            parameters.addValue(
                    "neighbourhood",
                    "%" + escapeLikePattern(
                            filter.getNeighbourhood().toLowerCase(Locale.ROOT)
                    ) + "%"
            );
        }

        if (hasValues(filter.getPropertyTypeIds())) {
            conditions.add(listingAlias + ".property_type_id IN (:propertyTypeIds)");
            parameters.addValue("propertyTypeIds", filter.getPropertyTypeIds());
        }

        addCountCondition(
                conditions,
                parameters,
                listingAlias + ".bedroom_count",
                "bedroomCounts",
                expandBedroomCounts(filter.getBedroomCounts()),
                BEDROOM_PLUS_THRESHOLD
        );
        addCountCondition(
                conditions,
                parameters,
                listingAlias + ".bathroom_count",
                "bathroomCounts",
                filter.getBathroomCounts(),
                BATHROOM_PLUS_THRESHOLD
        );
        addCountCondition(
                conditions,
                parameters,
                listingAlias + ".toilet_count",
                "toiletCounts",
                filter.getToiletCounts(),
                TOILET_PLUS_THRESHOLD
        );

        if (filter.getMinRent() != null) {
            conditions.add(listingAlias + ".rent_amount >= :minRent");
            parameters.addValue("minRent", filter.getMinRent());
        }
        if (filter.getMaxRent() != null) {
            conditions.add(listingAlias + ".rent_amount <= :maxRent");
            parameters.addValue("maxRent", filter.getMaxRent());
        }

        return conditions;
    }

    private void addEqualCondition(
            List<String> conditions,
            MapSqlParameterSource parameters,
            String column,
            String parameterName,
            Object value
    ) {
        if (value != null) {
            conditions.add(column + " = :" + parameterName);
            parameters.addValue(parameterName, value);
        }
    }

    private void addCountCondition(
            List<String> conditions,
            MapSqlParameterSource parameters,
            String column,
            String parameterName,
            Set<Integer> selectedCounts,
            int plusThreshold
    ) {
        if (!hasValues(selectedCounts)) {
            return;
        }

        Set<Integer> exactCounts = new LinkedHashSet<>(selectedCounts);
        boolean includesPlus = exactCounts.remove(plusThreshold);
        List<String> alternatives = new ArrayList<>();

        if (!exactCounts.isEmpty()) {
            alternatives.add(column + " IN (:" + parameterName + ")");
            parameters.addValue(parameterName, exactCounts);
        }
        if (includesPlus) {
            String plusParameter = parameterName + "Plus";
            alternatives.add(column + " >= :" + plusParameter);
            parameters.addValue(plusParameter, plusThreshold);
        }

        conditions.add("(" + String.join(" OR ", alternatives) + ")");
    }

    private Set<Integer> expandBedroomCounts(Set<Integer> selectedCounts) {
        if (!hasValues(selectedCounts) || !selectedCounts.contains(1)) {
            return selectedCounts;
        }

        Set<Integer> expanded = new LinkedHashSet<>(selectedCounts);
        expanded.add(0);
        return expanded;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private boolean hasValues(Set<?> values) {
        return values != null && !values.isEmpty();
    }

    private String escapeLikePattern(String value) {
        return value
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
    }
}
