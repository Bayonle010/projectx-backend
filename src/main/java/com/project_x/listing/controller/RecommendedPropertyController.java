package com.project_x.listing.controller;

import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyDetailsResponse;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.service.PersonalizedPropertyService;
import com.project_x.listing.service.PublicPropertyService;
import com.project_x.listing.service.SimilarPropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/recommended-properties")
@RequiredArgsConstructor
public class RecommendedPropertyController {

    private final PublicPropertyService publicPropertyService;
    private final PersonalizedPropertyService personalizedPropertyService;
    private final SimilarPropertyService similarPropertyService;

    @GetMapping
    public ResponseEntity<ApiResponse> fetchRecommendedProperties(
            @ModelAttribute PropertySearchFilterRequest filter,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        Page<AvailablePropertyResponse> response = personalizedPropertyService
                .fetchRecommendedProperties(filter, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Recommended properties fetched",
                "Personalized properties fetched successfully",
                response.getContent(),
                PaginationAdapters.toMeta(response)
        ));
    }

    /**
     * Authenticated clients use this route for property details so a durable
     * VIEW_DETAILS interaction can be recorded without changing the public
     * property-details route.
     */
    @GetMapping("/{propertyId}")
    public ResponseEntity<ApiResponse> fetchPublishedProperty(
            @PathVariable UUID propertyId,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        AvailablePropertyDetailsResponse response =
                publicPropertyService.fetchPublishedPropertyForUser(
                        propertyId,
                        authenticationIdentity
                );

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Property fetched",
                "Published property fetched successfully",
                response,
                null
        ));
    }

    @GetMapping("/{propertyId}/similar")
    public ResponseEntity<ApiResponse> fetchSimilarProperties(
            @PathVariable UUID propertyId,
            @ModelAttribute SimilarPropertyRequest request,
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "20") Long pageSize,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        Page<AvailablePropertyResponse> response = similarPropertyService
                .fetchSimilarPropertiesForUser(
                        propertyId,
                        request,
                        page,
                        pageSize,
                        authenticationIdentity
                );

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Similar properties fetched",
                "Personalized similar properties fetched successfully",
                response.getContent(),
                PaginationAdapters.toMeta(response)
        ));
    }
}
