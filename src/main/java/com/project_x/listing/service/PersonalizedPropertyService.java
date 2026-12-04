package com.project_x.listing.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.PublicPropertyFilterRequest;
import com.project_x.listing.dto.response.PublicPropertyResponse;
import org.springframework.data.domain.Page;

public interface PersonalizedPropertyService {

    Page<PublicPropertyResponse> fetchRecommendedProperties(PublicPropertyFilterRequest filter, AuthenticationIdentity authenticationIdentity);
}
