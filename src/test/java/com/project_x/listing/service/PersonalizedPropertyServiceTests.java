package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.builder.PublicPropertyResponseBuilder;
import com.project_x.listing.dto.request.PublicPropertyFilterRequest;
import com.project_x.listing.dto.response.PublicPropertyResponse;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.PersonalizedPropertyRepository;
import com.project_x.listing.repository.PublicPropertySearchHit;
import com.project_x.listing.service.impl.PersonalizedPropertyServiceImpl;
import com.project_x.listing.validation.PublicPropertyFilterValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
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
    private PublicPropertyFilterValidator filterValidator;
    private NearbyLocationContextResolver locationContextResolver;
    private PersonalizedPropertyServiceImpl service;

    @BeforeEach
    void setUp() {
        personalizedRepository = mock(PersonalizedPropertyRepository.class);
        listingRepository = mock(ListingRepository.class);
        imageRepository = mock(ListingImageRepository.class);
        filterValidator = mock(PublicPropertyFilterValidator.class);
        locationContextResolver = mock(NearbyLocationContextResolver.class);
        service = new PersonalizedPropertyServiceImpl(
                personalizedRepository,
                listingRepository,
                imageRepository,
                new PublicPropertyResponseBuilder(),
                filterValidator,
                locationContextResolver
        );
    }

    @Test
    void preservesPersonalizedRankingAndLocationMetadataInResponse() {
        UUID userId = UUID.randomUUID();
        UUID firstListingId = UUID.randomUUID();
        UUID secondListingId = UUID.randomUUID();
        PublicPropertyFilterRequest filter = new PublicPropertyFilterRequest();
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
                    new PublicPropertySearchHit(
                            firstListingId,
                            450L,
                            LocationMatchLevel.NEARBY
                    ),
                    new PublicPropertySearchHit(
                            secondListingId,
                            null,
                            LocationMatchLevel.STATE
                    )
            ), pageable, 2);
        });
        when(listingRepository.findByIdIn(any())).thenReturn(List.of(
                Listing.builder().id(secondListingId).build(),
                Listing.builder().id(firstListingId).build()
        ));
        when(imageRepository.findByListing_IdInAndPosition(any(), anyInt()))
                .thenReturn(List.of());

        Page<PublicPropertyResponse> result =
                service.fetchRecommendedProperties(filter, identity);

        assertThat(result.getContent())
                .extracting(PublicPropertyResponse::id)
                .containsExactly(firstListingId, secondListingId);
        assertThat(result.getContent().getFirst().distanceMeters())
                .isEqualTo(450L);
        assertThat(result.getContent().getFirst().locationMatchLevel())
                .isEqualTo(LocationMatchLevel.NEARBY);
        assertThat(result.getContent().get(1).locationMatchLevel())
                .isEqualTo(LocationMatchLevel.STATE);
        verify(filterValidator).validateAndNormalize(filter);
        verify(personalizedRepository).search(
                eq(userId),
                same(filter),
                any(Pageable.class)
        );
    }
}
