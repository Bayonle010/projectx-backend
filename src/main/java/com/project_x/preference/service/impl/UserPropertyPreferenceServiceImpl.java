package com.project_x.preference.service.impl;

import com.project_x.adress.entity.Lga;
import com.project_x.adress.entity.State;
import com.project_x.adress.service.LocationService;
import com.project_x.core.exception.BadRequestException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.entity.Amenity;
import com.project_x.listing.entity.PropertyType;
import com.project_x.listing.repository.AmenityRepository;
import com.project_x.listing.repository.PropertyTypeRepository;
import com.project_x.preference.dto.request.SaveUserPropertyPreferenceRequest;
import com.project_x.preference.dto.response.PreferenceOptionResponse;
import com.project_x.preference.dto.response.UserPropertyPreferenceResponse;
import com.project_x.preference.entity.UserPropertyPreference;
import com.project_x.preference.repository.UserPropertyPreferenceRepository;
import com.project_x.preference.service.UserPropertyPreferenceService;
import com.project_x.user.entity.User;
import com.project_x.user.enums.PreferenceOnboardingStatus;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserPropertyPreferenceServiceImpl
        implements UserPropertyPreferenceService {

    private final UserPropertyPreferenceRepository preferenceRepository;
    private final UserService userService;
    private final LocationService locationService;
    private final PropertyTypeRepository propertyTypeRepository;
    private final AmenityRepository amenityRepository;

    @Override
    @Transactional
    public UserPropertyPreferenceResponse save(
            SaveUserPropertyPreferenceRequest request,
            AuthenticationIdentity authenticationIdentity
    ) {
        validateRequest(request);

        User user = userService.fetchAuthenticatedUser(authenticationIdentity);
        State state = locationService.findState(request.stateId());
        Lga lga = locationService.findLga(request.lgaId());

        if (!Objects.equals(lga.getState().getId(), state.getId())) {
            throw new BadRequestException("Selected local government area does not belong to the selected state");
        }

        Set<PropertyType> propertyTypes = resolvePropertyTypes(request.propertyTypeIds());
        Set<Amenity> amenities = resolveAmenities(request.amenityIds());

        UserPropertyPreference preference = preferenceRepository
                .findByUser_Id(user.getId())
                .orElseGet(() -> UserPropertyPreference.builder().user(user).build());

        preference.setState(state);
        preference.setLga(lga);
        preference.setNeighbourhood(normalizeNeighbourhood(request.neighbourhood()));
        preference.setBedroomCount(request.bedroomCount());
        preference.setMinRent(request.minRent());
        preference.setMaxRent(request.maxRent());
        preference.setRentPaymentFrequency(request.rentPaymentFrequency());
        replaceContents(preference.getPropertyTypes(), propertyTypes);
        replaceContents(preference.getAmenities(), amenities);

        user.setPreferenceOnboardingStatus(PreferenceOnboardingStatus.COMPLETED);
        UserPropertyPreference saved = preferenceRepository.saveAndFlush(preference);

        return toResponse(user.getPreferenceOnboardingStatus(), saved);
    }

    @Override
    @Transactional(readOnly = true)
    public UserPropertyPreferenceResponse fetch(
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);
        UserPropertyPreference preference = preferenceRepository
                .findByUser_Id(user.getId())
                .orElse(null);

        return toResponse(user.getPreferenceOnboardingStatus(), preference);
    }

    @Override
    @Transactional
    public UserPropertyPreferenceResponse skip(
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);

        if (user.getPreferenceOnboardingStatus()
                == PreferenceOnboardingStatus.COMPLETED) {
            throw new BadRequestException("Completed preference onboarding cannot be skipped");
        }

        user.setPreferenceOnboardingStatus(PreferenceOnboardingStatus.SKIPPED);

        return toResponse(PreferenceOnboardingStatus.SKIPPED, null);
    }

    private void validateRequest(SaveUserPropertyPreferenceRequest request) {
        if (request.stateId() == null || request.lgaId() == null) {
            throw new BadRequestException(
                    "State and local government area are required"
            );
        }

        if (request.propertyTypeIds() == null
                || request.propertyTypeIds().isEmpty()) {
            throw new BadRequestException("Select at least one property type");
        }

        if (request.propertyTypeIds().contains(null)) {
            throw new BadRequestException("Property type IDs cannot contain null values");
        }

        if (request.amenityIds() != null
                && request.amenityIds().contains(null)) {
            throw new BadRequestException(
                    "Amenity IDs cannot contain null values"
            );
        }

        if (request.bedroomCount() != null
                && request.bedroomCount() < 0) {
            throw new BadRequestException(
                    "Bedroom count cannot be negative"
            );
        }

        validateRentRange(request.minRent(), request.maxRent());
    }

    private void validateRentRange(BigDecimal minRent, BigDecimal maxRent) {
        if (minRent != null && minRent.signum() < 0) {
            throw new BadRequestException("Minimum rent cannot be negative");
        }

        if (maxRent != null && maxRent.signum() < 0) {
            throw new BadRequestException(
                    "Maximum rent cannot be negative"
            );
        }

        if (minRent != null && maxRent != null && minRent.compareTo(maxRent) > 0) {
            throw new BadRequestException("Minimum rent cannot be greater than maximum rent");
        }
    }

    private Set<PropertyType> resolvePropertyTypes(Set<UUID> requestedIds) {
        Set<UUID> distinctIds = new LinkedHashSet<>(requestedIds);
        List<PropertyType> propertyTypes = propertyTypeRepository
                .findAllByIdInAndActiveTrue(distinctIds);

        if (propertyTypes.size() != distinctIds.size()) {
            throw new BadRequestException(
                    "One or more selected property types do not exist or are inactive"
            );
        }

        return new LinkedHashSet<>(propertyTypes);
    }

    private Set<Amenity> resolveAmenities(Set<UUID> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty()) {
            return new LinkedHashSet<>();
        }

        Set<UUID> distinctIds = new LinkedHashSet<>(requestedIds);
        List<Amenity> amenities = amenityRepository
                .findAllByIdInAndActiveTrue(distinctIds);

        if (amenities.size() != distinctIds.size()) {
            throw new BadRequestException(
                    "One or more selected amenities do not exist or are inactive"
            );
        }

        return new LinkedHashSet<>(amenities);
    }

    private String normalizeNeighbourhood(String neighbourhood) {
        if (neighbourhood == null || neighbourhood.isBlank()) {
            return null;
        }

        return neighbourhood.trim();
    }

    private <T> void replaceContents(Set<T> target, Set<T> replacement) {
        target.clear();
        target.addAll(replacement);
    }

    private UserPropertyPreferenceResponse toResponse(
            PreferenceOnboardingStatus status,
            UserPropertyPreference preference
    ) {
        if (preference == null) {
            return UserPropertyPreferenceResponse.builder()
                    .onboardingStatus(status)
                    .propertyTypes(List.of())
                    .amenities(List.of())
                    .build();
        }

        return UserPropertyPreferenceResponse.builder()
                .onboardingStatus(status)
                .stateId(preference.getState().getId())
                .stateName(preference.getState().getName())
                .lgaId(preference.getLga().getId())
                .lgaName(preference.getLga().getName())
                .neighbourhood(preference.getNeighbourhood())
                .propertyTypes(toPropertyTypeOptions(
                        preference.getPropertyTypes()
                ))
                .bedroomCount(preference.getBedroomCount())
                .minRent(preference.getMinRent())
                .maxRent(preference.getMaxRent())
                .rentPaymentFrequency(
                        preference.getRentPaymentFrequency()
                )
                .amenities(toAmenityOptions(preference.getAmenities()))
                .createdAt(preference.getCreatedAt())
                .updatedAt(preference.getUpdatedAt())
                .build();
    }

    private List<PreferenceOptionResponse> toPropertyTypeOptions(
            Set<PropertyType> propertyTypes
    ) {
        return propertyTypes.stream()
                .map(propertyType -> new PreferenceOptionResponse(propertyType.getId(), propertyType.getName()))
                .sorted(optionComparator())
                .toList();
    }

    private List<PreferenceOptionResponse> toAmenityOptions(
            Set<Amenity> amenities
    ) {
        return amenities.stream()
                .map(amenity -> new PreferenceOptionResponse(amenity.getId(), amenity.getName()))
                .sorted(optionComparator())
                .toList();
    }

    private Comparator<PreferenceOptionResponse> optionComparator() {
        return Comparator.comparing(
                PreferenceOptionResponse::name,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        );
    }
}
