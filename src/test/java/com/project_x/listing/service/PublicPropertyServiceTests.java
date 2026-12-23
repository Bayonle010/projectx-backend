package com.project_x.listing.service;

import com.project_x.adress.entity.Lga;
import com.project_x.adress.entity.State;
import com.project_x.adress.repository.LgaRepository;
import com.project_x.adress.repository.StateRepository;
import com.project_x.core.exception.BadRequestException;
import com.project_x.interaction.service.InteractionEventRecorder;
import com.project_x.listing.builder.AvailablePropertyResponseBuilder;
import com.project_x.listing.dto.projection.PropertyCardProjection;
import com.project_x.listing.dto.projection.PropertyCoverProjection;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.response.AvailablePropertyDetailsResponse;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.entity.PropertyType;
import com.project_x.listing.enums.ListingStatus;
import com.project_x.listing.enums.LocationMatchLevel;
import com.project_x.listing.repository.ListingImageRepository;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.listing.repository.PropertyTypeRepository;
import com.project_x.listing.repository.PublicPropertyLocationRepository;
import com.project_x.listing.repository.PropertySearchHit;
import com.project_x.listing.service.impl.PublicPropertyServiceImpl;
import com.project_x.listing.validation.PropertySearchFilterValidator;
import com.project_x.user.entity.User;
import com.project_x.savedproperty.repository.SavedPropertyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PublicPropertyServiceTests {

    @Test
    void fetchesOnlyPublishedPropertiesAndLoadsCoversInOneBatch() {
        UUID listingId = UUID.randomUUID();
        PropertyCardProjection card = card(listingId);
        PropertyCoverProjection cover = mock(PropertyCoverProjection.class);
        when(cover.getListingId()).thenReturn(listingId);
        when(cover.getUrl()).thenReturn("https://images.example/cover.jpg");
        AtomicReference<Pageable> requestedPageable =
                new AtomicReference<>();
        AtomicReference<List<UUID>> coverListingIds =
                new AtomicReference<>();
        AtomicInteger coverQueries = new AtomicInteger();

        ListingRepository listingRepository = repository(
                ListingRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals("findPropertyCardsByIdIn")) {
                        return List.of(card);
                    }
                    return defaultValue(method.getReturnType());
                }
        );
        ListingImageRepository imageRepository = repository(
                ListingImageRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals(
                            "findByListing_IdInAndPosition"
                    )) {
                        coverQueries.incrementAndGet();
                        coverListingIds.set(
                                List.copyOf((List<UUID>) arguments[0])
                        );
                        return List.of(cover);
                    }
                    return defaultValue(method.getReturnType());
                }
        );

        PropertySearchFilterRequest filter =
                new PropertySearchFilterRequest();

        Page<AvailablePropertyResponse> result = service(
                listingRepository,
                imageRepository,
                (filterRequest, pageable) -> {
                    requestedPageable.set(pageable);
                    return new PageImpl<>(List.of(new PropertySearchHit(listingId, null, null)), pageable, 1);
                }
        ).fetchPublishedProperties(filter);

        assertThat(requestedPageable.get().getPageNumber()).isZero();
        assertThat(requestedPageable.get().getPageSize()).isEqualTo(20);
        assertThat(coverQueries.get()).isEqualTo(1);
        assertThat(coverListingIds.get()).containsExactly(listingId);
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().getFirst().coverImageUrl())
                .isEqualTo("https://images.example/cover.jpg");
        assertThat(result.getContent().getFirst().locationMatchLevel()).isNull();
    }

    @Test
    void fetchesOnlyPublishedPropertyAndHidesUnsharedExactAddress() {
        UUID listingId = UUID.randomUUID();
        Listing listing = listing(listingId);
        listing.setShareAddressWithSeekers(false);
        listing.setAddressLine("12 Private Street");
        listing.setLandmark("Private landmark");
        listing.setLatitude(6.6018);
        listing.setLongitude(3.3515);

        AtomicReference<UUID> requestedId = new AtomicReference<>();
        AtomicReference<ListingStatus> requestedStatus =
                new AtomicReference<>();

        ListingRepository listingRepository = repository(
                ListingRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals("findByIdAndStatus")) {
                        requestedId.set((UUID) arguments[0]);
                        requestedStatus.set((ListingStatus) arguments[1]);
                        return Optional.of(listing);
                    }
                    return defaultValue(method.getReturnType());
                }
        );

        AvailablePropertyDetailsResponse result = service(
                listingRepository,
                repository(
                        ListingImageRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                )
        ).fetchPublishedProperty(listingId);

        assertThat(requestedId.get()).isEqualTo(listingId);
        assertThat(requestedStatus.get())
                .isEqualTo(ListingStatus.PUBLISHED);
        assertThat(result.isBookmarked()).isFalse();
        assertThat(result.exactAddressShared()).isFalse();
        assertThat(result.addressLine()).isNull();
        assertThat(result.landmark()).isNull();
        assertThat(result.latitude()).isNull();
        assertThat(result.longitude()).isNull();
    }

    @Test
    void rejectsLgaFilterWhenStateIsMissing() {
        PropertySearchFilterRequest filter =
                new PropertySearchFilterRequest();
        filter.setLgaId(UUID.randomUUID());

        PublicPropertyServiceImpl service = service(
                repository(
                        ListingRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                ),
                repository(
                        ListingImageRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                )
        );

        assertThatThrownBy(() ->
                service.fetchPublishedProperties(filter)
        )
                .isInstanceOf(BadRequestException.class)
                .hasMessage(
                        "Select a state before selecting a local government area"
                );
    }

    @Test
    void acceptsZeroAsStudioBedroomFilter() {
        AtomicInteger listingQueries = new AtomicInteger();

        ListingRepository listingRepository = repository(
                ListingRepository.class,
                (proxy, method, arguments) -> {
                    if (
                            method.getName().equals("findPropertyCardsByIdIn")
                    ) {
                        throw new AssertionError("Empty search must not load cards");
                    }
                    return defaultValue(method.getReturnType());
                }
        );

        PropertySearchFilterRequest filter =
                new PropertySearchFilterRequest();
        filter.setBedroomCounts(Set.of(0));

        Page<AvailablePropertyResponse> result = service(
                listingRepository,
                repository(
                        ListingImageRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                ),
                (filterRequest, pageable) -> {
                    listingQueries.incrementAndGet();
                    assertThat(filterRequest.getBedroomCounts()).containsExactly(0);
                    return Page.empty(pageable);
                }
        ).fetchPublishedProperties(filter);

        assertThat(listingQueries.get()).isEqualTo(1);
        assertThat(result).isEmpty();
    }

    @Test
    void usesNearbySearchAndReturnsDistanceWithoutExposingCoordinates() {
        UUID listingId = UUID.randomUUID();
        Listing listing = listing(listingId);
        listing.setLatitude(6.6018);
        listing.setLongitude(3.3515);

        ListingRepository listingRepository = repository(
                ListingRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals("findPropertyCardsByIdIn")) {
                        return List.of(card(listingId));
                    }
                    return defaultValue(method.getReturnType());
                }
        );
        PublicPropertyLocationRepository locationRepository = repository(
                PublicPropertyLocationRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals("search")) {
                        Pageable pageable = (Pageable) arguments[1];
                        return new PageImpl<>(
                                List.of(new PropertySearchHit(
                                        listingId,
                                        1250L,
                                        LocationMatchLevel.NEARBY
                                )),
                                pageable,
                                1
                        );
                    }
                    return defaultValue(method.getReturnType());
                }
        );
        PropertySearchFilterRequest filter = new PropertySearchFilterRequest();
        filter.setNearLatitude(6.6000);
        filter.setNearLongitude(3.3500);

        Page<AvailablePropertyResponse> result = service(
                listingRepository,
                repository(
                        ListingImageRepository.class,
                        (proxy, method, arguments) -> List.of()
                ),
                locationRepository
        ).fetchPublishedProperties(filter);

        AvailablePropertyResponse response = result.getContent().getFirst();
        assertThat(response.distanceMeters()).isEqualTo(1250L);
        assertThat(response.locationMatchLevel()).isEqualTo(LocationMatchLevel.NEARBY);
    }

    @Test
    void resolvesMissingStateAndLgaFromNearbyCoordinates() {
        UUID stateId = UUID.randomUUID();
        UUID lgaId = UUID.randomUUID();
        AtomicInteger resolutionCalls = new AtomicInteger();
        AtomicReference<PropertySearchFilterRequest> searchedFilter =
                new AtomicReference<>();

        NearbyLocationContextResolver resolver = (latitude, longitude) -> {
            resolutionCalls.incrementAndGet();
            assertThat(latitude).isEqualTo(6.6018);
            assertThat(longitude).isEqualTo(3.3515);
            return new NearbyLocationContextResolver.LocationContext(
                    stateId,
                    lgaId
            );
        };

        PublicPropertyLocationRepository locationRepository = repository(
                PublicPropertyLocationRepository.class,
                (proxy, method, arguments) -> {
                    if (method.getName().equals("search")) {
                        searchedFilter.set(
                                (PropertySearchFilterRequest) arguments[0]
                        );
                        return Page.empty((Pageable) arguments[1]);
                    }
                    return defaultValue(method.getReturnType());
                }
        );

        PropertySearchFilterRequest filter =
                new PropertySearchFilterRequest();
        filter.setNearLatitude(6.6018);
        filter.setNearLongitude(3.3515);

        service(
                repository(
                        ListingRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                ),
                repository(
                        ListingImageRepository.class,
                        (proxy, method, arguments) -> List.of()
                ),
                locationRepository,
                resolver
        ).fetchPublishedProperties(filter);

        assertThat(resolutionCalls.get()).isEqualTo(1);
        assertThat(searchedFilter.get().getNearStateId())
                .isEqualTo(stateId);
        assertThat(searchedFilter.get().getNearLgaId())
                .isEqualTo(lgaId);
    }

    private PublicPropertyServiceImpl service(
            ListingRepository listingRepository,
            ListingImageRepository imageRepository
    ) {
        return service(
                listingRepository,
                imageRepository,
                repository(
                        PublicPropertyLocationRepository.class,
                        (proxy, method, arguments) ->
                                defaultValue(method.getReturnType())
                )
        );
    }

    private PublicPropertyServiceImpl service(
            ListingRepository listingRepository,
            ListingImageRepository imageRepository,
            PublicPropertyLocationRepository locationRepository
    ) {
        return service(
                listingRepository,
                imageRepository,
                locationRepository,
                (latitude, longitude) ->
                        NearbyLocationContextResolver.LocationContext
                                .unresolved()
        );
    }

    private PublicPropertyServiceImpl service(
            ListingRepository listingRepository,
            ListingImageRepository imageRepository,
            PublicPropertyLocationRepository locationRepository,
            NearbyLocationContextResolver locationContextResolver
    ) {
        PropertySearchFilterValidator filterValidator =
                new PropertySearchFilterValidator(
                        repository(
                                StateRepository.class,
                                (proxy, method, arguments) ->
                                        defaultValue(method.getReturnType())
                        ),
                        repository(
                                LgaRepository.class,
                                (proxy, method, arguments) ->
                                        defaultValue(method.getReturnType())
                        ),
                        repository(
                                PropertyTypeRepository.class,
                                (proxy, method, arguments) ->
                                        defaultValue(method.getReturnType())
                        )
                );

        return new PublicPropertyServiceImpl(
                listingRepository,
                imageRepository,
                new AvailablePropertyResponseBuilder(),
                filterValidator,
                locationRepository,
                locationContextResolver,
                mock(InteractionEventRecorder.class),
                mock(SavedPropertyRepository.class)
        );
    }

    private PropertyCardProjection card(UUID listingId) {
        PropertyCardProjection card = mock(PropertyCardProjection.class);
        when(card.getId()).thenReturn(listingId);
        return card;
    }

    private Listing listing(UUID listingId) {
        State state = State.builder()
                .id(UUID.randomUUID())
                .name("Lagos")
                .build();
        Lga lga = Lga.builder()
                .id(UUID.randomUUID())
                .name("Ikeja")
                .state(state)
                .build();
        PropertyType propertyType = PropertyType.builder()
                .id(UUID.randomUUID())
                .name("Apartment/Flat")
                .build();
        User owner = User.builder()
                .id(UUID.randomUUID())
                .firstname("Test")
                .lastname("Owner")
                .isEmailVerified(true)
                .build();

        return Listing.builder()
                .id(listingId)
                .friendlyId("PX-PUBLIC-1")
                .status(ListingStatus.PUBLISHED)
                .state(state)
                .lga(lga)
                .propertyType(propertyType)
                .owner(owner)
                .createdAt(Instant.now())
                .build();
    }

    @SuppressWarnings("unchecked")
    private <T> T repository(
            Class<T> repositoryType,
            InvocationHandler handler
    ) {
        return (T) Proxy.newProxyInstance(
                repositoryType.getClassLoader(),
                new Class<?>[]{repositoryType},
                handler
        );
    }

    private Object defaultValue(Class<?> returnType) {
        if (!returnType.isPrimitive()) {
            return null;
        }
        if (returnType == boolean.class) {
            return false;
        }
        if (returnType == char.class) {
            return '\0';
        }
        if (returnType == long.class) {
            return 0L;
        }
        return 0;
    }
}
