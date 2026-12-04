package com.project_x.interaction.service;

import com.project_x.adress.entity.Lga;
import com.project_x.adress.entity.State;
import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.entity.UserPropertyAffinity;
import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.repository.UserPropertyAffinityRepository;
import com.project_x.listing.entity.Amenity;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.entity.PropertyType;
import com.project_x.listing.enums.RentPaymentFrequency;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.user.entity.User;
import com.project_x.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserPropertyAffinityUpdaterTests {

    private ListingRepository listingRepository;
    private UserPropertyAffinityRepository affinityRepository;
    private InteractionSignalWeightResolver weightResolver;
    private DailyViewScoringGuard dailyViewScoringGuard;
    private UserRepository userRepository;
    private UserPropertyAffinityUpdater updater;

    @BeforeEach
    void setUp() {
        listingRepository = mock(ListingRepository.class);
        affinityRepository = mock(UserPropertyAffinityRepository.class);
        weightResolver = mock(InteractionSignalWeightResolver.class);
        dailyViewScoringGuard = mock(DailyViewScoringGuard.class);
        userRepository = mock(UserRepository.class);
        updater = new UserPropertyAffinityUpdater(
                listingRepository,
                affinityRepository,
                weightResolver,
                dailyViewScoringGuard,
                userRepository,
                new AffinityScoreCalculator()
        );
    }

    @Test
    void repeatedViewOfSameListingOnSameDayDoesNotChangeScores() {
        InteractionEventMessage event = event(InteractionType.VIEW_DETAILS);
        when(weightResolver.resolve(event)).thenReturn(1D);
        when(dailyViewScoringGuard.claim(event)).thenReturn(false);

        updater.update(event);

        verify(listingRepository, never()).findPreferenceSignalsById(any());
        verify(affinityRepository, never()).save(any());
    }

    @Test
    void appliesSignalToEveryRecommendationDimensionOnTheListing() {
        InteractionEventMessage event = event(InteractionType.BOOKMARKED);
        Listing listing = listing();
        User user = User.builder().id(event.userId()).build();
        when(weightResolver.resolve(event)).thenReturn(5D);
        when(listingRepository.findPreferenceSignalsById(event.listingId()))
                .thenReturn(Optional.of(listing));
        when(userRepository.findByIdForUpdate(event.userId()))
                .thenReturn(Optional.of(user));
        when(affinityRepository.findForUpdate(any(), any(), anyString()))
                .thenReturn(Optional.empty());

        updater.update(event);

        ArgumentCaptor<UserPropertyAffinity> affinityCaptor =
                ArgumentCaptor.forClass(UserPropertyAffinity.class);
        verify(affinityRepository, times(9)).save(affinityCaptor.capture());
        assertThat(affinityCaptor.getAllValues())
                .anySatisfy(affinity -> {
                    assertThat(affinity.getDimension())
                            .isEqualTo(AffinityDimension.NEIGHBOURHOOD);
                    assertThat(affinity.getAffinityValue())
                            .isEqualTo("ikeja gra");
                    assertThat(affinity.getScore()).isEqualTo(5D);
                });
        verify(dailyViewScoringGuard, never()).claim(any());
    }

    private Listing listing() {
        State state = State.builder().id(UUID.randomUUID()).name("Lagos").build();
        Lga lga = Lga.builder()
                .id(UUID.randomUUID())
                .name("Ikeja")
                .state(state)
                .build();
        PropertyType propertyType = PropertyType.builder()
                .id(UUID.randomUUID())
                .name("Apartment")
                .build();

        return Listing.builder()
                .state(state)
                .lga(lga)
                .neighbourhood("  Ikeja GRA ")
                .propertyType(propertyType)
                .bedroomCount(3)
                .rentAmount(BigDecimal.valueOf(2_500_000))
                .rentPaymentFrequency(RentPaymentFrequency.ANNUALLY)
                .amenities(Set.of(
                        Amenity.builder().id(UUID.randomUUID()).build(),
                        Amenity.builder().id(UUID.randomUUID()).build()
                ))
                .build();
    }

    private InteractionEventMessage event(InteractionType interactionType) {
        return new InteractionEventMessage(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                interactionType,
                Instant.now(),
                Map.of()
        );
    }
}
