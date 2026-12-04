package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.response.AvailablePropertyDetailsResponse;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface PublicPropertyService {

    Page<AvailablePropertyResponse> fetchPublishedProperties(PropertySearchFilterRequest filter);

    AvailablePropertyDetailsResponse fetchPublishedProperty(UUID propertyId);

    AvailablePropertyDetailsResponse fetchPublishedPropertyForUser(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    );
}
