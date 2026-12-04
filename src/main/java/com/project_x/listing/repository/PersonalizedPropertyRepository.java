package com.project_x.listing.repository;

import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface PersonalizedPropertyRepository {

    Page<PropertySearchHit> search(
            UUID userId,
            PropertySearchFilterRequest filter,
            Pageable pageable
    );
}
