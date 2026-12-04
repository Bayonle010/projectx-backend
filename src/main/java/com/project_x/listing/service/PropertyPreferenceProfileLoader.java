package com.project_x.listing.service;

import com.project_x.interaction.config.InteractionLearningPolicy;
import com.project_x.interaction.entity.UserPropertyAffinity;
import com.project_x.interaction.repository.UserPropertyAffinityRepository;
import com.project_x.preference.entity.UserPropertyPreference;
import com.project_x.preference.repository.UserPropertyPreferenceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Loads explicit and learned preferences once per personalized ranking request.
 * Learned scores are decayed at read time so older behaviour gradually loses
 * influence even when no new interaction has occurred.
 */
@Component
@RequiredArgsConstructor
public class PropertyPreferenceProfileLoader {

    private final UserPropertyAffinityRepository affinityRepository;
    private final UserPropertyPreferenceRepository preferenceRepository;

    public PropertyPreferenceProfile load(UUID userId) {
        // Guest suggestions use objective similarity only.
        if (userId == null) {
            return PropertyPreferenceProfile.empty();
        }

        Instant now = Instant.now();
        Map<PropertyPreferenceProfile.AffinityKey, Double> scores =
                new LinkedHashMap<>();
        affinityRepository.findByUser_Id(userId).forEach(affinity ->
                scores.put(
                        new PropertyPreferenceProfile.AffinityKey(affinity.getDimension(), affinity.getAffinityValue()
                        ),
                        effectiveScore(affinity, now)
                )
        );
        UserPropertyPreference preference = preferenceRepository
                .findWithDetailsByUser_Id(userId)
                .orElse(null);

        return new PropertyPreferenceProfile(
                preference,
                Map.copyOf(scores)
        );
    }

    private double effectiveScore(
            UserPropertyAffinity affinity,
            Instant now
    ) {
        double elapsedSeconds = Math.max(
                0,
                Duration.between(
                        affinity.getLastInteractionAt(),
                        now
                ).toMillis() / 1_000D
        );
        // After one half-life 50% remains; after two, 25% remains.
        double decay = Math.pow(
                0.5,
                elapsedSeconds / InteractionLearningPolicy.halfLifeSeconds()
        );
        return affinity.getScore() * decay;
    }
}
