package com.project_x.listing.service.impl;

import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.dto.projection.ListingAmenityReferenceProjection;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.SimilarPropertyRepository;
import com.project_x.listing.service.CurrentLocationScoreCalculator;
import com.project_x.listing.service.NearbyLocationContextResolver;
import com.project_x.listing.service.PropertyPreferenceProfile;
import com.project_x.listing.service.PropertyPreferenceProfileLoader;
import com.project_x.listing.service.PropertyPreferenceScoreCalculator;
import com.project_x.listing.service.PropertySimilarityScoreCalculator;
import com.project_x.listing.service.SimilarPropertyService;
import com.project_x.listing.validation.SimilarPropertyRequestValidator;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Orchestrates similar-property suggestions without hydrating every published
 * listing. It selects bounded IDs, ranks all of them by lightweight features,
 * and fetches complete listing cards only for the requested page.
 */
@Service
@RequiredArgsConstructor
public class SimilarPropertyServiceImpl implements SimilarPropertyService {

    private static final int COVER_IMAGE_POSITION = 0;

    private final SimilarPropertyRepository similarPropertyRepository;
    private final ListingRepository listingRepository;
    private final ListingImageRepository listingImageRepository;
    private final AvailablePropertyResponseBuilder responseBuilder;
    private final SimilarPropertyRequestValidator requestValidator;
    private final NearbyLocationContextResolver locationContextResolver;
    private final PropertySimilarityScoreCalculator similarityScoreCalculator;
    private final PropertyPreferenceProfileLoader preferenceProfileLoader;
    private final PropertyPreferenceScoreCalculator preferenceScoreCalculator;
    private final CurrentLocationScoreCalculator locationScoreCalculator;
    private final SavedPropertyRepository savedPropertyRepository;

    @Override
    public Page<AvailablePropertyResponse> fetchSimilarProperties(
            UUID propertyId,
            SimilarPropertyRequest request,
            Long page,
            Long pageSize
    ) {
        return fetch(propertyId, request, page, pageSize, null);
    }

    @Override
    public Page<AvailablePropertyResponse> fetchSimilarPropertiesForUser(
            UUID propertyId,
            SimilarPropertyRequest request,
            Long page,
            Long pageSize,
            AuthenticationIdentity authenticationIdentity
    ) {
        return fetch(
                propertyId,
                request,
                page,
                pageSize,
                UUID.fromString(authenticationIdentity.getId())
        );
    }

    private Page<AvailablePropertyResponse> fetch(
            UUID propertyId,
            SimilarPropertyRequest request,
            Long page,
            Long pageSize,
            UUID userId
    ) {
        requestValidator.validate(request);
        resolveMissingLocationContext(request);
        // Order comes from the ranking below, not from a database sort.
        Pageable pageable = PaginationAdapters.createUnsortedPageRequest(
                page,
                pageSize
        );
        SimilarPropertyFeatures source = listingRepository
                .findSimilaritySourceFeatures(
                        propertyId,
                        ListingStatus.PUBLISHED
                )
                .map(SimilarPropertyFeatures::from)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Property not found"
                ));
        // Bound the pool before the more detailed Java scoring stage.
        List<UUID> candidateIds = similarPropertyRepository.findCandidateIds(
                propertyId
        );
        if (candidateIds.isEmpty()) {
            return Page.empty(pageable);
        }

        List<SimilarPropertyFeatures> candidates = listingRepository
                .findSimilarityCandidateFeatures(
                        candidateIds,
                        ListingStatus.PUBLISHED
                )
                .stream()
                .map(SimilarPropertyFeatures::from)
                .toList();
        Map<UUID, Set<UUID>> amenitiesByListing = fetchAmenityIds(
                source,
                candidates
        );
        SimilarPropertyFeatures enrichedSource = source.withAmenityIds(
                amenitiesByListing.getOrDefault(source.id(), Set.of())
        );
        List<SimilarPropertyFeatures> enrichedCandidates = candidates.stream()
                .map(candidate -> candidate.withAmenityIds(
                        amenitiesByListing.getOrDefault(
                                candidate.id(),
                                Set.of()
                        )
                ))
                .toList();
        PropertyPreferenceProfile preferenceProfile =
                preferenceProfileLoader.load(userId);
        // Personal and location boosts reorder but do not replace similarity.
        // Rank every candidate before slicing so pages run strongest to weakest.
        List<RankedCandidate> pageCandidates = enrichedCandidates.stream()
                .map(candidate -> rank(
                        enrichedSource,
                        candidate,
                        request,
                        preferenceProfile
                ))
                .sorted(rankingComparator())
                .skip(pageable.getOffset())
                .limit(pageable.getPageSize())
                .toList();

        return new PageImpl<>(
                buildResponses(pageCandidates, userId),
                pageable,
                candidates.size()
        );
    }

    private RankedCandidate rank(
            SimilarPropertyFeatures source,
            SimilarPropertyFeatures candidate,
            SimilarPropertyRequest request,
            PropertyPreferenceProfile preferenceProfile
    ) {
        double similarityScore = similarityScoreCalculator.calculate(
                source,
                candidate
        );
        double preferenceScore = preferenceScoreCalculator.calculate(
                candidate,
                preferenceProfile
        );
        CurrentLocationScoreCalculator.Result location =
                locationScoreCalculator.calculate(candidate, request);

        return new RankedCandidate(
                candidate,
                similarityScore + preferenceScore + location.score(),
                similarityScore,
                location
        );
    }

    private Comparator<RankedCandidate> rankingComparator() {
        // Stable tie-breakers make repeated results deterministic.
        return Comparator
                .comparingDouble(RankedCandidate::totalScore)
                .reversed()
                .thenComparing(
                        Comparator.comparingDouble(
                                RankedCandidate::similarityScore
                        ).reversed()
                )
                .thenComparingLong(candidate ->
                        candidate.location().distanceMeters() == null
                                ? Long.MAX_VALUE
                                : candidate.location().distanceMeters()
                )
                .thenComparing(
                        candidate -> candidate.features().createdAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())
                )
                .thenComparing(
                        candidate -> candidate.features().id(),
                        Comparator.reverseOrder()
                );
    }

    private void resolveMissingLocationContext(SimilarPropertyRequest request) {
        if (request.getNearLatitude() == null
                || (request.getNearStateId() != null
                && request.getNearLgaId() != null)) {
            return;
        }

        NearbyLocationContextResolver.LocationContext context =
                locationContextResolver.resolve(
                        request.getNearLatitude(),
                        request.getNearLongitude()
                );

        if (request.getNearStateId() == null) {
            request.setNearStateId(context.stateId());
        }
        if (request.getNearLgaId() == null
                && request.getNearStateId() != null
                && request.getNearStateId().equals(context.stateId())) {
            request.setNearLgaId(context.lgaId());
        }
    }

    private List<AvailablePropertyResponse> buildResponses(
            List<RankedCandidate> rankedCandidates,
            UUID userId
    ) {
        if (rankedCandidates.isEmpty()) {
            return List.of();
        }

        List<UUID> rankedIds = rankedCandidates.stream()
                .map(candidate -> candidate.features().id())
                .toList();
        // Fetch only card fields for the listings on the requested page.
        Map<UUID, PropertyCardProjection> listingsById = listingRepository
                .findPropertyCardsByIdIn(rankedIds)
                .stream()
                .collect(Collectors.toMap(PropertyCardProjection::getId, listing -> listing));
        Map<UUID, String> coverImageUrls = fetchCoverImageUrls(rankedIds);
        // Guests have no bookmarks.
        Set<UUID> bookmarkedIds = userId == null
                ? Set.of()
                : savedPropertyRepository.findBookmarkedListingIds(userId, rankedIds);

        return rankedCandidates.stream()
                .filter(candidate -> listingsById.containsKey(
                        candidate.features().id()
                ))
                .map(candidate -> {
                    PropertyCardProjection listing = listingsById.get(
                            candidate.features().id()
                    );
                    return responseBuilder.toResponse(
                            listing,
                            coverImageUrls.get(listing.getId()),
                            candidate.location().distanceMeters(),
                            candidate.location().matchLevel(),
                            bookmarkedIds.contains(listing.getId())
                    );
                })
                .toList();
    }

    private Map<UUID, Set<UUID>> fetchAmenityIds(
            SimilarPropertyFeatures source,
            List<SimilarPropertyFeatures> candidates
    ) {
        List<UUID> listingIds = java.util.stream.Stream.concat(
                        java.util.stream.Stream.of(source.id()),
                        candidates.stream().map(SimilarPropertyFeatures::id)
                )
                .distinct()
                .toList();
        Map<UUID, Set<UUID>> amenityIds = new HashMap<>();
        for (ListingAmenityReferenceProjection reference
                : listingRepository.findAmenityReferences(listingIds)) {
            amenityIds.computeIfAbsent(
                    reference.getListingId(),
                    ignored -> new HashSet<>()
            ).add(reference.getAmenityId());
        }
        return amenityIds;
    }

    private Map<UUID, String> fetchCoverImageUrls(List<UUID> listingIds) {
        if (listingIds.isEmpty()) {
            return Map.of();
        }

        return listingImageRepository.findByListing_IdInAndPosition(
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

    private record RankedCandidate(
            SimilarPropertyFeatures features,
            double totalScore,
            double similarityScore,
            CurrentLocationScoreCalculator.Result location
    ) {
    }
}
