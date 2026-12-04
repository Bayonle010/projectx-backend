package com.project_x.preference.repository;

import com.project_x.preference.entity.UserPropertyPreference;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserPropertyPreferenceRepository
        extends JpaRepository<UserPropertyPreference, UUID> {

    Optional<UserPropertyPreference> findByUser_Id(UUID userId);

    @EntityGraph(attributePaths = {
            "state",
            "lga",
            "propertyTypes",
            "amenities"
    })
    Optional<UserPropertyPreference> findWithDetailsByUser_Id(UUID userId);
}
