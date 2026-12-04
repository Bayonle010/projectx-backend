package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import org.springframework.data.domain.Page;

public interface PersonalizedPropertyService {

    Page<AvailablePropertyResponse> fetchRecommendedProperties(PropertySearchFilterRequest filter, AuthenticationIdentity authenticationIdentity);
}
