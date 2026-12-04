package com.project_x.savedproperty.service.impl;

import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.entity.ListingImage;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.savedproperty.dto.SavedPropertyResponse;
import com.project_x.savedproperty.entity.SavedProperty;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import com.project_x.savedproperty.service.SavedPropertyService;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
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

        listingRepository.findByIdAndStatus(propertyId, ListingStatus.PUBLISHED
        ).orElseThrow(() -> new ResourceNotFoundException("Published property not found"));

        int inserted = savedPropertyRepository.insertIfAbsent(UUID.randomUUID(), user.getId(), propertyId);

        if (inserted == 1) {
            interactionEventRecorder.record(user.getId(), propertyId, InteractionType.BOOKMARKED);
        }

        SavedProperty savedProperty = savedPropertyRepository
                .findByUser_IdAndListing_Id(user.getId(), propertyId)
                .orElseThrow(() -> new IllegalStateException("Saved property could not be loaded"));

        String coverImageUrl = fetchCoverImageUrls(List.of(savedProperty.getListing())).get(propertyId);

        return toResponse(savedProperty, coverImageUrl);
    }

    @Override
    @Transactional
    public void remove(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    ) {
        User user = userService.fetchAuthenticatedUser(authenticationIdentity);

        savedPropertyRepository.findByUser_IdAndListing_Id(
                user.getId(),
                propertyId
        ).ifPresent(savedProperty -> {
            savedPropertyRepository.delete(savedProperty);
            interactionEventRecorder.record(user.getId(), propertyId, InteractionType.BOOKMARK_REMOVED);
        });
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

        Page<SavedProperty> savedProperties = savedPropertyRepository
                .findByUser_IdAndListing_Status(user.getId(), ListingStatus.PUBLISHED, pageable);

        Map<UUID, String> coverImageUrls = fetchCoverImageUrls(savedProperties.getContent().stream()
                .map(SavedProperty::getListing).toList());

        return savedProperties.map(savedProperty -> toResponse(
                savedProperty,
                coverImageUrls.get(savedProperty.getListing().getId())
        ));
    }

    private SavedPropertyResponse toResponse(
            SavedProperty savedProperty,
            String coverImageUrl
    ) {
        return SavedPropertyResponse.builder()
                .savedPropertyId(savedProperty.getId())
                .savedAt(savedProperty.getCreatedAt())
                .property(responseBuilder.toResponse(
                        savedProperty.getListing(),
                        coverImageUrl
                ))
                .build();
    }

    private Map<UUID, String> fetchCoverImageUrls(
            Collection<Listing> listings
    ) {
        List<UUID> listingIds = listings.stream()
                .map(Listing::getId)
                .toList();

        if (listingIds.isEmpty()) {
            return Map.of();
        }

        return listingImageRepository
                .findByListing_IdInAndPosition(listingIds, COVER_IMAGE_POSITION)
                .stream()
                .collect(Collectors.toMap(
                        image -> image.getListing().getId(),
                        ListingImage::getUrl,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
    }
}
