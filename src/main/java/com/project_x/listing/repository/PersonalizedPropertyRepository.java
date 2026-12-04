package com.project_x.listing.repository;

import com.project_x.listing.dto.request.PublicPropertyFilterRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PersonalizedPropertyRepository {

    Page<PublicPropertySearchHit> search(
            UUID userId,
            PublicPropertyFilterRequest filter,
            Pageable pageable
    );
}
