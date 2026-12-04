package com.project_x.interaction.repository;

import com.project_x.interaction.entity.UserPropertyDailyView;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.UUID;

public interface UserPropertyDailyViewRepository
        extends JpaRepository<UserPropertyDailyView, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO user_property_daily_views (
                id,
                user_id,
                listing_id,
                viewed_on
            ) VALUES (
                :id,
                :userId,
                :listingId,
                :viewedOn
            )
            ON CONFLICT (user_id, listing_id, viewed_on) DO NOTHING
  """, nativeQuery = true)
    int claimDailyView(
            @Param("id") UUID id,
            @Param("userId") UUID userId,
            @Param("listingId") UUID listingId,
            @Param("viewedOn") LocalDate viewedOn
    );

    @Modifying
    @Query(value = """
            DELETE FROM user_property_daily_views
            WHERE viewed_on < :cutoff
            """, nativeQuery = true)
    int deleteBefore(@Param("cutoff") LocalDate cutoff);
}
