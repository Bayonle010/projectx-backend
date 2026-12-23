package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import org.springframework.data.domain.Page;

import java.util.UUID;

/** Provides guest and authenticated similar properties, strongest matches first. */
public interface SimilarPropertyService {

    Page<AvailablePropertyResponse> fetchSimilarProperties(
            UUID propertyId,
            SimilarPropertyRequest request,
            Long page,
            Long pageSize
    );

    Page<AvailablePropertyResponse> fetchSimilarPropertiesForUser(
            UUID propertyId,
            SimilarPropertyRequest request,
            Long page,
            Long pageSize,
            AuthenticationIdentity authenticationIdentity
    );
}
