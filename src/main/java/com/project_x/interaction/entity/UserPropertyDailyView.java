package com.project_x.interaction.entity;

import com.project_x.listing.entity.Listing;
import com.project_x.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "user_property_daily_views",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_property_daily_view",
                columnNames = {"user_id", "listing_id", "viewed_on"}
        )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPropertyDailyView {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_property_daily_view_user")
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "listing_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_property_daily_view_listing")
    )
    private Listing listing;

    @Column(name = "viewed_on", nullable = false, updatable = false)
    private LocalDate viewedOn;
}
