package com.project_x.interaction.entity;

import com.project_x.interaction.enums.AffinityDimension;
import com.project_x.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "user_property_affinities",
        uniqueConstraints = @UniqueConstraint(name = "uk_user_property_affinity_value", columnNames = {"user_id", "dimension", "affinity_value"}),
        indexes = @Index(name = "idx_user_property_affinity_ranking", columnList = "user_id, dimension, score")
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPropertyAffinity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_user_property_affinity_user")
    )
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private AffinityDimension dimension;

    @Column(name = "affinity_value", nullable = false, length = 180, updatable = false)
    private String affinityValue;

    @Column(nullable = false)
    private double score;

    @Column(name = "last_interaction_at", nullable = false)
    private Instant lastInteractionAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
