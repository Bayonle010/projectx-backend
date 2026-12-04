package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.entity.UserPropertyAffinity;
import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.interaction.enums.InteractionType;
import com.project_x.interaction.enums.RentBand;
import com.project_x.interaction.repository.UserPropertyAffinityRepository;
import com.project_x.listing.entity.Amenity;
import com.project_x.listing.entity.Listing;
import com.project_x.listing.repository.ListingRepository;
import com.project_x.user.entity.User;
import com.project_x.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserPropertyAffinityUpdater {

    private final ListingRepository listingRepository;
    private final UserPropertyAffinityRepository affinityRepository;
    private final InteractionSignalWeightResolver weightResolver;
    private final DailyViewScoringGuard dailyViewScoringGuard;
    private final UserRepository userRepository;
    private final AffinityScoreCalculator scoreCalculator;

    @Transactional(propagation = Propagation.MANDATORY)
    public void update(InteractionEventMessage event) {
        double scoreDelta = weightResolver.resolve(event);
        if (Double.compare(scoreDelta, 0) == 0) {
            return;
        }

        if (event.interactionType() == InteractionType.VIEW_DETAILS && !dailyViewScoringGuard.claim(event)) {
            return;
        }

        listingRepository.findPreferenceSignalsById(event.listingId())
                // Serializing updates per user also protects the first insert,
                // where no affinity row exists yet for a row-level lock.
                .ifPresent(listing -> userRepository
                        .findByIdForUpdate(event.userId())
                        .ifPresent(user -> applySignals(
                                event,
                                listing,
                                user,
                                scoreDelta
                        ))
                );
    }

    private void applySignals(
            InteractionEventMessage event,
            Listing listing,
            User user,
            double scoreDelta
    ) {
        Instant updatedAt = Instant.now();
        preferenceSignals(listing).forEach(signal -> applySignal(
                event,
                user,
                signal,
                scoreDelta,
                updatedAt
        ));
    }

    private void applySignal(
            InteractionEventMessage event,
            User user,
            PreferenceSignal signal,
            double scoreDelta,
            Instant updatedAt
    ) {
        UserPropertyAffinity affinity = affinityRepository.findForUpdate(
                event.userId(),
                signal.dimension(),
                signal.value()
        ).orElseGet(() -> UserPropertyAffinity.builder()
                .id(UUID.randomUUID())
                .user(user)
                .dimension(signal.dimension())
                .affinityValue(signal.value())
                .score(0)
                .lastInteractionAt(event.occurredAt())
                .updatedAt(updatedAt)
                .build());

        AffinityScoreCalculator.Result result = scoreCalculator.apply(
                affinity.getScore(),
                affinity.getLastInteractionAt(),
                scoreDelta,
                event.occurredAt()
        );

        affinity.setScore(result.score());
        affinity.setLastInteractionAt(result.lastInteractionAt());
        affinity.setUpdatedAt(updatedAt);
        affinityRepository.save(affinity);
    }

    private List<PreferenceSignal> preferenceSignals(Listing listing) {
        List<PreferenceSignal> signals = new ArrayList<>();

        if (listing.getState() != null) {
            add(signals, AffinityDimension.STATE, listing.getState().getId());
        }
        if (listing.getLga() != null) {
            add(signals, AffinityDimension.LGA, listing.getLga().getId());
        }
        if (hasText(listing.getNeighbourhood())) {
            signals.add(new PreferenceSignal(
                    AffinityDimension.NEIGHBOURHOOD,
                    listing.getNeighbourhood().trim().toLowerCase(Locale.ROOT)
            ));
        }
        if (listing.getPropertyType() != null) {
            add(
                    signals,
                    AffinityDimension.PROPERTY_TYPE,
                    listing.getPropertyType().getId()
            );
        }
        if (listing.getBedroomCount() != null) {
            signals.add(new PreferenceSignal(
                    AffinityDimension.BEDROOM_COUNT,
                    listing.getBedroomCount().toString()
            ));
        }
        if (listing.getRentAmount() != null) {
            signals.add(new PreferenceSignal(
                    AffinityDimension.RENT_BAND,
                    RentBand.from(listing.getRentAmount()).name()
            ));
        }
        if (listing.getRentPaymentFrequency() != null) {
            signals.add(new PreferenceSignal(
                    AffinityDimension.RENT_PAYMENT_FREQUENCY,
                    listing.getRentPaymentFrequency().name()
            ));
        }
        if (listing.getAmenities() != null) {
            listing.getAmenities().stream()
                    .map(Amenity::getId)
                    .filter(java.util.Objects::nonNull)
                    .forEach(amenityId -> add(
                            signals,
                            AffinityDimension.AMENITY,
                            amenityId
                    ));
        }

        return signals.stream()
                .distinct()
                .sorted(Comparator
                        .comparing(PreferenceSignal::dimension)
                        .thenComparing(PreferenceSignal::value))
                .toList();
    }

    private void add(
            List<PreferenceSignal> signals,
            AffinityDimension dimension,
            UUID value
    ) {
        if (value != null) {
            signals.add(new PreferenceSignal(dimension, value.toString()));
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record PreferenceSignal(
            AffinityDimension dimension,
            String value
    ) {
    }
}
