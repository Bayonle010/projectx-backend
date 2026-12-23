package com.project_x.savedproperty.service.impl;

import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.savedproperty.dto.SavedPropertyResponse;
import com.project_x.savedproperty.dto.SavedPropertyCardProjection;
import com.project_x.savedproperty.entity.SavedProperty;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import com.project_x.savedproperty.service.SavedPropertyService;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SavedPropertyServiceImpl implements SavedPropertyService {

    private static final int COVER_IMAGE_POSITION = 0;

    private final SavedPropertyRepository savedPropertyRepository;
    private final ListingRepository listingRepository;
    private final ListingImageRepository listingImageRepository;
    private final AvailablePropertyResponseBuilder responseBuilder;
    private final UserService userService;
    private final InteractionEventRecorder interactionEventRecorder;

    @Override
    @Transactional
    public SavedPropertyResponse save(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);

        if (!listingRepository.existsByIdAndStatus(propertyId, ListingStatus.PUBLISHED)) {
            throw new ResourceNotFoundException("Published property not found");
        }

        int inserted = savedPropertyRepository.insertIfAbsent(UUID.randomUUID(), user.getId(), propertyId);

        if (inserted == 1) {
            interactionEventRecorder.record(user.getId(), propertyId, InteractionType.BOOKMARKED);
        }

        SavedPropertyCardProjection savedProperty = savedPropertyRepository
                .findSavedCard(user.getId(), propertyId)
                .orElseThrow(() -> new IllegalStateException("Saved property could not be loaded"));

        String coverImageUrl = fetchCoverImageUrls(List.of(propertyId)).get(propertyId);

        return toResponse(savedProperty, coverImageUrl);
    }

    @Override
    @Transactional
    public void remove(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);

        SavedProperty savedProperty = savedPropertyRepository
                .findByUser_IdAndListing_Id(user.getId(), propertyId)
                .orElseThrow(() -> new ResourceNotFoundException("Bookmark not found"));

        savedPropertyRepository.delete(savedProperty);
        interactionEventRecorder.record(user.getId(), propertyId, InteractionType.BOOKMARK_REMOVED);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SavedPropertyResponse> fetch(
            Long page,
            Long pageSize,
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);
        Pageable pageable = PaginationAdapters.createPageRequestWithRecentFirstsSortOrder(page, pageSize);

        // The JPQL explicitly orders by bookmark timestamps/IDs, avoiding
        // ambiguous sort aliases shared by the listing card projection.
        Page<SavedPropertyCardProjection> savedProperties = savedPropertyRepository.findSavedCards(
                user.getId(), ListingStatus.PUBLISHED,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));

        Map<UUID, String> coverImageUrls = fetchCoverImageUrls(savedProperties.getContent().stream()
                .map(SavedPropertyCardProjection::getId).toList());

        List<SavedPropertyResponse> responses = savedProperties.getContent().stream().map(savedProperty -> toResponse(
                savedProperty,
                coverImageUrls.get(savedProperty.getId())
        )).toList();
        return new PageImpl<>(responses, pageable, savedProperties.getTotalElements());
    }

    private SavedPropertyResponse toResponse(
            SavedPropertyCardProjection savedProperty,
            String coverImageUrl
    ) {
        return SavedPropertyResponse.builder()
                .savedPropertyId(savedProperty.getSavedPropertyId())
                .savedAt(savedProperty.getSavedAt())
                .property(responseBuilder.toResponse(
                        savedProperty,
                        coverImageUrl, null, null, true
                ))
                .build();
    }

    private Map<UUID, String> fetchCoverImageUrls(List<UUID> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }

        return listingImageRepository
                .findByListing_IdInAndPosition(listingIds, COVER_IMAGE_POSITION)
                .stream()
                .collect(Collectors.toMap(
                        PropertyCoverProjection::getListingId,
                        PropertyCoverProjection::getUrl,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
    }
}
