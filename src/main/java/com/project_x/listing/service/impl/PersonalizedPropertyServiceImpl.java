package com.project_x.listing.service.impl;

import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.PersonalizedPropertyRepository;
import com.project_x.listing.repository.PropertySearchHit;
import com.project_x.listing.service.NearbyLocationContextResolver;
import com.project_x.listing.service.PersonalizedPropertyService;
import com.project_x.listing.validation.PropertySearchFilterValidator;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PersonalizedPropertyServiceImpl
        implements PersonalizedPropertyService {

    private static final int COVER_IMAGE_POSITION = 0;

    private final PersonalizedPropertyRepository personalizedRepository;
    private final ListingRepository listingRepository;
    private final ListingImageRepository listingImageRepository;
    private final AvailablePropertyResponseBuilder responseBuilder;
    private final PropertySearchFilterValidator filterValidator;
    private final NearbyLocationContextResolver locationContextResolver;
    private final SavedPropertyRepository savedPropertyRepository;

    @Override
    public Page<AvailablePropertyResponse> fetchRecommendedProperties(PropertySearchFilterRequest filter, AuthenticationIdentity authenticationIdentity) {
        filterValidator.validateAndNormalize(filter);
        resolveMissingLocationContext(filter);

        Pageable pageable = PaginationAdapters.createPageRequestWithRecentFirstsSortOrder(filter.getPage(), filter.getPageSize());
        UUID userId = UUID.fromString(authenticationIdentity.getId());

        Page<PropertySearchHit> hitPage = personalizedRepository.search(userId, filter, pageable);

        return buildResponsePage(userId, hitPage, pageable);
    }

    private Page<AvailablePropertyResponse> buildResponsePage(UUID userId, Page<PropertySearchHit> hitPage, Pageable pageable) {
        List<UUID> listingIds = hitPage.getContent().stream().map(PropertySearchHit::listingId).toList();

        Map<UUID, PropertyCardProjection> listingsById = listingIds.isEmpty()
                ? Map.of()
                : listingRepository.findPropertyCardsByIdIn(listingIds).stream()
                .collect(Collectors.toMap(PropertyCardProjection::getId, listing -> listing));

        List<UUID> availableIds = listingIds.stream()
                .filter(listingsById::containsKey)
                .toList();
        Map<UUID, String> coverImageUrls = fetchCoverImageUrls(availableIds);
        Set<UUID> bookmarkedIds = availableIds.isEmpty()
                ? Set.of()
                : savedPropertyRepository.findBookmarkedListingIds(userId, availableIds);

        List<AvailablePropertyResponse> responses = hitPage.getContent().stream()
                .map(hit -> {
                    PropertyCardProjection listing = listingsById.get(hit.listingId());
                    if (listing == null) {
                        return null;
                    }
                    return responseBuilder.toResponse(
                            listing,
                            coverImageUrls.get(listing.getId()),
                            hit.distanceMeters(),
                            hit.locationMatchLevel(),
                            bookmarkedIds.contains(listing.getId())
                    );
                })
                .filter(java.util.Objects::nonNull)
                .toList();

        return new PageImpl<>(responses, pageable, hitPage.getTotalElements());
    }

    private void resolveMissingLocationContext(
            PropertySearchFilterRequest filter
    ) {
        if (filter.getNearLatitude() == null
                || (filter.getNearStateId() != null
                && filter.getNearLgaId() != null)) {
            return;
        }

        NearbyLocationContextResolver.LocationContext context =
                locationContextResolver.resolve(
                        filter.getNearLatitude(),
                        filter.getNearLongitude()
                );

        if (filter.getNearStateId() == null) {
            filter.setNearStateId(context.stateId());
        }

        if (filter.getNearLgaId() == null
                && filter.getNearStateId() != null
                && filter.getNearStateId().equals(context.stateId())) {
            filter.setNearLgaId(context.lgaId());
        }
    }

    private Map<UUID, String> fetchCoverImageUrls(List<UUID> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }

        return listingImageRepository
                .findByListing_IdInAndPosition(
                        listingIds,
                        COVER_IMAGE_POSITION
                )
                .stream()
                .collect(Collectors.toMap(
                        PropertyCoverProjection::getListingId,
                        PropertyCoverProjection::getUrl,
                        (first, ignored) -> first,
                        LinkedHashMap::new
                ));
    }
}
