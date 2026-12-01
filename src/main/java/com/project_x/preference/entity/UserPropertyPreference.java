package com.project_x.preference.entity;

import com.project_x.adress.entity.Lga;
import com.project_x.adress.entity.State;
import com.project_x.listing.entity.Amenity;
import com.project_x.listing.entity.PropertyType;
import com.project_x.listing.enums.RentPaymentFrequency;
import com.project_x.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "user_property_preferences",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_user_property_preference_user",
                columnNames = "user_id"
        )
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserPropertyPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true, updatable = false, foreignKey = @ForeignKey(name = "fk_user_property_preference_user"))
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "state_id", foreignKey = @ForeignKey(name = "fk_user_property_preference_state"))
    private State state;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lga_id", foreignKey = @ForeignKey(name = "fk_user_property_preference_lga"))
    private Lga lga;

    @Column(length = 150)
    private String neighbourhood;

    @Column(name = "bedroom_count")
    private Integer bedroomCount;

    @Column(name = "min_rent", precision = 19, scale = 2)
    private BigDecimal minRent;

    @Column(name = "max_rent", precision = 19, scale = 2)
    private BigDecimal maxRent;

    @Enumerated(EnumType.STRING)
    @Column(name = "rent_payment_frequency", length = 20)
    private RentPaymentFrequency rentPaymentFrequency;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_preference_property_types",
            joinColumns = @JoinColumn(
                    name = "preference_id",
                    nullable = false,
                    foreignKey = @ForeignKey(
                            name = "fk_user_preference_property_type_preference"
                    )
            ),
            inverseJoinColumns = @JoinColumn(
                    name = "property_type_id",
                    nullable = false,
                    foreignKey = @ForeignKey(
                            name = "fk_user_preference_property_type"
                    )
            ),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_user_preference_property_type",
                    columnNames = {"preference_id", "property_type_id"}
            )
    )
    @Builder.Default
    private Set<PropertyType> propertyTypes = new LinkedHashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "user_preference_amenities",
            joinColumns = @JoinColumn(
                    name = "preference_id",
                    nullable = false,
                    foreignKey = @ForeignKey(
                            name = "fk_user_preference_amenity_preference"
                    )
            ),
            inverseJoinColumns = @JoinColumn(
                    name = "amenity_id",
                    nullable = false,
                    foreignKey = @ForeignKey(
                            name = "fk_user_preference_amenity"
                    )
            ),
            uniqueConstraints = @UniqueConstraint(
                    name = "uk_user_preference_amenity",
                    columnNames = {"preference_id", "amenity_id"}
            )
    )
    @Builder.Default
    private Set<Amenity> amenities = new LinkedHashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
