package com.project_x.interaction.service;

import com.project_x.interaction.dto.InteractionEventMessage;
import com.project_x.interaction.repository.UserPropertyDailyViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DailyViewScoringGuard {

    private final UserPropertyDailyViewRepository dailyViewRepository;

    public boolean claim(InteractionEventMessage event) {
        LocalDate viewedOn = LocalDate.ofInstant(
                event.occurredAt(),
                ZoneOffset.UTC
        );

        return dailyViewRepository.claimDailyView(
                UUID.randomUUID(),
                event.userId(),
                event.listingId(),
                viewedOn
        ) == 1;
    }
}
