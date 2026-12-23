package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.PersonalizedPropertyRepository;
import com.project_x.listing.repository.PropertySearchHit;
import com.project_x.listing.service.impl.PersonalizedPropertyServiceImpl;
import com.project_x.listing.validation.PropertySearchFilterValidator;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PersonalizedPropertyServiceTests {

    private PersonalizedPropertyRepository personalizedRepository;
    private ListingRepository listingRepository;
    private ListingImageRepository imageRepository;
    private PropertySearchFilterValidator filterValidator;
    private NearbyLocationContextResolver locationContextResolver;
    private SavedPropertyRepository savedPropertyRepository;
    private PersonalizedPropertyServiceImpl service;

    @BeforeEach
    void setUp() {
        personalizedRepository = mock(PersonalizedPropertyRepository.class);
        listingRepository = mock(ListingRepository.class);
        imageRepository = mock(ListingImageRepository.class);
        filterValidator = mock(PropertySearchFilterValidator.class);
        locationContextResolver = mock(NearbyLocationContextResolver.class);
        savedPropertyRepository = mock(SavedPropertyRepository.class);
        service = new PersonalizedPropertyServiceImpl(
                personalizedRepository,
                listingRepository,
                imageRepository,
                new AvailablePropertyResponseBuilder(),
                filterValidator,
                locationContextResolver,
                savedPropertyRepository
        );
    }

    @Test
    void preservesPersonalizedRankingAndLocationMetadataInResponse() {
        UUID userId = UUID.randomUUID();
        UUID firstListingId = UUID.randomUUID();
        UUID secondListingId = UUID.randomUUID();
        PropertySearchFilterRequest filter = new PropertySearchFilterRequest();
        AuthenticationIdentity identity = AuthenticationIdentity.builder()
                .id(userId.toString())
                .build();

        when(personalizedRepository.search(
                any(),
                any(),
                any(Pageable.class)
        )).thenAnswer(invocation -> {
            Pageable pageable = invocation.getArgument(2);
            return new PageImpl<>(List.of(
                    new PropertySearchHit(
                            firstListingId,
                            450L,
                            LocationMatchLevel.NEARBY
                    ),
                    new PropertySearchHit(
                            secondListingId,
                            null,
                            LocationMatchLevel.STATE
                    )
            ), pageable, 2);
        });
        PropertyCardProjection firstCard = mock(PropertyCardProjection.class);
        PropertyCardProjection secondCard = mock(PropertyCardProjection.class);
        UUID ownerId = UUID.randomUUID();
        when(firstCard.getId()).thenReturn(firstListingId);
        when(firstCard.getOwnerId()).thenReturn(ownerId);
        when(firstCard.getOwnerFirstName()).thenReturn("Bayo");
        when(secondCard.getId()).thenReturn(secondListingId);
        when(listingRepository.findPropertyCardsByIdIn(any())).thenReturn(List.of(secondCard, firstCard));
        when(imageRepository.findByListing_IdInAndPosition(any(), anyInt()))
                .thenReturn(List.of());

        when(savedPropertyRepository.findBookmarkedListingIds(userId, List.of(firstListingId, secondListingId)))
                .thenReturn(Set.of(secondListingId));

        Page<AvailablePropertyResponse> result =
                service.fetchRecommendedProperties(filter, identity);

        assertThat(result.getContent())
                .extracting(AvailablePropertyResponse::id)
                .containsExactly(firstListingId, secondListingId);
        assertThat(result.getContent())
                .extracting(AvailablePropertyResponse::isBookmarked)
                .containsExactly(false, true);
        assertThat(result.getContent().getFirst().distanceMeters())
                .isEqualTo(450L);
        assertThat(result.getContent().getFirst().locationMatchLevel())
                .isEqualTo(LocationMatchLevel.NEARBY);
        assertThat(result.getContent().get(1).locationMatchLevel())
                .isEqualTo(LocationMatchLevel.STATE);
        assertThat(result.getContent().getFirst().owner().id()).isEqualTo(ownerId);
        assertThat(result.getContent().getFirst().owner().firstName()).isEqualTo("Bayo");
        assertThat(result.getContent().get(1).owner()).isNull();
        verify(listingRepository).findPropertyCardsByIdIn(List.of(firstListingId, secondListingId));
        verify(filterValidator).validateAndNormalize(filter);
        verify(personalizedRepository).search(
                eq(userId),
                same(filter),
                any(Pageable.class)
        );
    }
}
