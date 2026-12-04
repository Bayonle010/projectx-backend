package com.project_x.listing.repository;

import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PublicPropertyLocationRepository {

    Page<PropertySearchHit> search(PropertySearchFilterRequest filter, Pageable pageable);
}
