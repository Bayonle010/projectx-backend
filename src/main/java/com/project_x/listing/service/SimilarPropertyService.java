package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;

import java.util.List;
import java.util.UUID;

/** Provides guest and authenticated similar-property suggestions. */
public interface SimilarPropertyService {

    List<AvailablePropertyResponse> fetchSimilarProperties(
            UUID propertyId,
            SimilarPropertyRequest request
    );

    List<AvailablePropertyResponse> fetchSimilarPropertiesForUser(
            UUID propertyId,
            SimilarPropertyRequest request,
            AuthenticationIdentity authenticationIdentity
    );
}
