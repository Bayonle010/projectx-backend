package com.project_x.listing.service;

import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.internal.SimilarPropertyFeatures;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.dto.projection.SimilarPropertyFeaturesProjection;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.SimilarPropertyRepository;
import com.project_x.listing.service.impl.SimilarPropertyServiceImpl;
import com.project_x.listing.validation.SimilarPropertyRequestValidator;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SimilarPropertyServiceTests {

    private SimilarPropertyRepository similarPropertyRepository;
    private ListingRepository listingRepository;
    private ListingImageRepository imageRepository;
    private SimilarPropertyRequestValidator requestValidator;
    private PropertySimilarityScoreCalculator similarityScoreCalculator;
    private PropertyPreferenceProfileLoader preferenceProfileLoader;
    private PropertyPreferenceScoreCalculator preferenceScoreCalculator;
    private CurrentLocationScoreCalculator locationScoreCalculator;
    private SavedPropertyRepository savedPropertyRepository;
    private SimilarPropertyServiceImpl service;

    @BeforeEach
    void setUp() {
        similarPropertyRepository = mock(SimilarPropertyRepository.class);
        listingRepository = mock(ListingRepository.class);
        imageRepository = mock(ListingImageRepository.class);
        requestValidator = mock(SimilarPropertyRequestValidator.class);
        similarityScoreCalculator = mock(
                PropertySimilarityScoreCalculator.class
        );
        preferenceProfileLoader = mock(PropertyPreferenceProfileLoader.class);
        preferenceScoreCalculator = mock(
                PropertyPreferenceScoreCalculator.class
        );
        locationScoreCalculator = mock(CurrentLocationScoreCalculator.class);
        when(preferenceProfileLoader.load(any()))
                .thenReturn(PropertyPreferenceProfile.empty());
        savedPropertyRepository = mock(SavedPropertyRepository.class);
        service = new SimilarPropertyServiceImpl(
                similarPropertyRepository,
                listingRepository,
                imageRepository,
                new AvailablePropertyResponseBuilder(),
                requestValidator,
                mock(NearbyLocationContextResolver.class),
                similarityScoreCalculator,
                preferenceProfileLoader,
                preferenceScoreCalculator,
                locationScoreCalculator,
                savedPropertyRepository
        );
    }

    @Test
    void guestSuggestionsAreRankedByTheJavaScorers() {
        UUID sourceId = UUID.randomUUID();
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        SimilarPropertyRequest request = new SimilarPropertyRequest();
        SimilarPropertyFeatures source = features(sourceId);
        SimilarPropertyFeatures first = features(firstId);
        SimilarPropertyFeatures second = features(secondId);
        SimilarPropertyFeaturesProjection sourceProjection = projection(source);
        SimilarPropertyFeaturesProjection firstProjection = projection(first);
        SimilarPropertyFeaturesProjection secondProjection = projection(second);
        PropertyCardProjection firstListing = card(firstId);
        PropertyCardProjection secondListing = card(secondId);
        when(listingRepository.findSimilaritySourceFeatures(
                sourceId,
                ListingStatus.PUBLISHED
        )).thenReturn(Optional.of(sourceProjection));
        when(similarPropertyRepository.findCandidateIds(sourceId))
                .thenReturn(List.of(firstId, secondId));
        when(listingRepository.findSimilarityCandidateFeatures(
                any(),
                any()
        ))
                .thenReturn(List.of(secondProjection, firstProjection));
        when(listingRepository.findAmenityReferences(any()))
                .thenReturn(List.of());
        when(listingRepository.findPropertyCardsByIdIn(any()))
                .thenReturn(List.of(secondListing, firstListing));
        when(similarityScoreCalculator.calculate(source, first))
                .thenReturn(90D);
        when(similarityScoreCalculator.calculate(source, second))
                .thenReturn(60D);
        when(locationScoreCalculator.calculate(any(), any()))
                .thenReturn(new CurrentLocationScoreCalculator.Result(
                        0,
                        null,
                        null
                ));
        when(imageRepository.findByListing_IdInAndPosition(any(), anyInt()))
                .thenReturn(List.of());

        List<AvailablePropertyResponse> result =
                service.fetchSimilarProperties(sourceId, request);

        assertThat(result)
                .extracting(AvailablePropertyResponse::id)
                .containsExactly(firstId, secondId);
        assertThat(result)
                .extracting(AvailablePropertyResponse::isBookmarked)
                .containsOnly(false);
        verify(savedPropertyRepository, never()).findBookmarkedListingIds(any(), any());
        verify(similarPropertyRepository).findCandidateIds(sourceId);
    }

    @Test
    void authenticatedSuggestionsUseProfileAndLocationBoosts() {
        UUID sourceId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        SimilarPropertyRequest request = new SimilarPropertyRequest();
        AuthenticationIdentity identity = AuthenticationIdentity.builder()
                .id(userId.toString())
                .build();
        SimilarPropertyFeatures source = features(sourceId);
        SimilarPropertyFeatures candidate = features(candidateId);
        SimilarPropertyFeaturesProjection sourceProjection = projection(source);
        SimilarPropertyFeaturesProjection candidateProjection = projection(
                candidate
        );
        PropertyCardProjection candidateListing = card(candidateId);
        PropertyPreferenceProfile profile = PropertyPreferenceProfile.empty();
        when(listingRepository.findSimilaritySourceFeatures(
                sourceId,
                ListingStatus.PUBLISHED
        )).thenReturn(Optional.of(sourceProjection));
        when(similarPropertyRepository.findCandidateIds(sourceId))
                .thenReturn(List.of(candidateId));
        when(listingRepository.findSimilarityCandidateFeatures(
                any(),
                any()
        ))
                .thenReturn(List.of(candidateProjection));
        when(listingRepository.findAmenityReferences(any()))
                .thenReturn(List.of());
        when(listingRepository.findPropertyCardsByIdIn(any()))
                .thenReturn(List.of(candidateListing));
        when(preferenceProfileLoader.load(userId)).thenReturn(profile);
        when(similarityScoreCalculator.calculate(source, candidate))
                .thenReturn(80D);
        when(preferenceScoreCalculator.calculate(candidate, profile))
                .thenReturn(10D);
        when(locationScoreCalculator.calculate(candidate, request))
                .thenReturn(new CurrentLocationScoreCalculator.Result(
                        5,
                        750L,
                        LocationMatchLevel.NEARBY
                ));
        when(imageRepository.findByListing_IdInAndPosition(any(), anyInt()))
                .thenReturn(List.of());

        when(savedPropertyRepository.findBookmarkedListingIds(userId, List.of(candidateId)))
                .thenReturn(Set.of(candidateId));

        List<AvailablePropertyResponse> result = service
                .fetchSimilarPropertiesForUser(sourceId, request, identity);

        assertThat(result.getFirst().isBookmarked()).isTrue();
        assertThat(result.getFirst().distanceMeters()).isEqualTo(750L);
        assertThat(result.getFirst().locationMatchLevel())
                .isEqualTo(LocationMatchLevel.NEARBY);
        verify(preferenceProfileLoader).load(userId);
        verify(preferenceScoreCalculator).calculate(candidate, profile);
    }

    @Test
    void missingOrUnpublishedSourcePropertyReturnsNotFound() {
        UUID sourceId = UUID.randomUUID();
        SimilarPropertyRequest request = new SimilarPropertyRequest();
        when(listingRepository.findSimilaritySourceFeatures(
                sourceId,
                ListingStatus.PUBLISHED
        )).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                service.fetchSimilarProperties(sourceId, request)
        ).isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Property not found");

        verify(similarPropertyRepository, never())
                .findCandidateIds(any());
    }

    private PropertyCardProjection card(UUID id) {
        PropertyCardProjection card = mock(PropertyCardProjection.class);
        when(card.getId()).thenReturn(id);
        return card;
    }

    private SimilarPropertyFeatures features(UUID id) {
        return new SimilarPropertyFeatures(
                id, null, null, null, null, null, null, null,
                null, null, Instant.now(), java.util.Set.of()
        );
    }

    private SimilarPropertyFeaturesProjection projection(
            SimilarPropertyFeatures features
    ) {
        SimilarPropertyFeaturesProjection projection = mock(
                SimilarPropertyFeaturesProjection.class
        );
        when(projection.getId()).thenReturn(features.id());
        when(projection.getStateId()).thenReturn(features.stateId());
        when(projection.getLgaId()).thenReturn(features.lgaId());
        when(projection.getNeighbourhood())
                .thenReturn(features.neighbourhood());
        when(projection.getPropertyTypeId())
                .thenReturn(features.propertyTypeId());
        when(projection.getBedroomCount())
                .thenReturn(features.bedroomCount());
        when(projection.getRentAmount()).thenReturn(features.rentAmount());
        when(projection.getRentPaymentFrequency())
                .thenReturn(features.rentPaymentFrequency());
        when(projection.getLatitude()).thenReturn(features.latitude());
        when(projection.getLongitude()).thenReturn(features.longitude());
        when(projection.getCreatedAt()).thenReturn(features.createdAt());
        return projection;
    }
}
