package com.project_x.interaction.repository;

import com.project_x.interaction.entity.UserPropertyAffinity;
import com.project_x.interaction.enums.AffinityDimension;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserPropertyAffinityRepository
        extends JpaRepository<UserPropertyAffinity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT affinity
            FROM UserPropertyAffinity affinity
            WHERE affinity.user.id = :userId
              AND affinity.dimension = :dimension
              AND affinity.affinityValue = :affinityValue
            """)
    Optional<UserPropertyAffinity> findForUpdate(
            @Param("userId") UUID userId,
            @Param("dimension") AffinityDimension dimension,
            @Param("affinityValue") String affinityValue
    );

    List<UserPropertyAffinity> findByUser_Id(UUID userId);
}
