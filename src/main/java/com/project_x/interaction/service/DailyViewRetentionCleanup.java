package com.project_x.interaction.service;

import com.project_x.interaction.config.InteractionLearningPolicy;
import com.project_x.interaction.repository.UserPropertyDailyViewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class DailyViewRetentionCleanup {

    private final UserPropertyDailyViewRepository dailyViewRepository;
    @Scheduled(
            cron = InteractionLearningPolicy.DAILY_VIEW_CLEANUP_CRON,
            zone = "UTC"
    )
    @Transactional
    public void deleteExpiredGuards() {
        LocalDate cutoff = LocalDate.now(ZoneOffset.UTC).minusDays(InteractionLearningPolicy.DAILY_VIEW_RETENTION_DAYS);
        dailyViewRepository.deleteBefore(cutoff);
    }
}
