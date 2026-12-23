package com.project_x.listing.controller;

import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.listing.dto.request.PropertySearchFilterRequest;
import com.project_x.listing.dto.request.SimilarPropertyRequest;
import com.project_x.listing.dto.response.AvailablePropertyDetailsResponse;
import com.project_x.listing.dto.response.AvailablePropertyResponse;
import com.project_x.listing.service.PublicPropertyService;
import com.project_x.listing.service.SimilarPropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/available-properties")
@RequiredArgsConstructor
public class PublicPropertyController {

    private final PublicPropertyService publicPropertyService;
    private final SimilarPropertyService similarPropertyService;

    @GetMapping
    public ResponseEntity<ApiResponse> fetchPublishedProperties(
            @ModelAttribute PropertySearchFilterRequest filter
    ) {
        Page<AvailablePropertyResponse> response =
                publicPropertyService.fetchPublishedProperties(filter);

        return ResponseEntity.ok(ResponseUtil.success(
                        0,
                        "Properties fetched",
                        "Published properties fetched successfully",
                        response.getContent(),
                        PaginationAdapters.toMeta(response)
                )
        );
    }

    @GetMapping("/{propertyId}")
    public ResponseEntity<ApiResponse> fetchPublishedProperty(
            @PathVariable UUID propertyId
    ) {
        AvailablePropertyDetailsResponse response =
                publicPropertyService.fetchPublishedProperty(propertyId);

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
            @RequestParam(defaultValue = "20") Long pageSize
    ) {
        Page<AvailablePropertyResponse> response = similarPropertyService
                .fetchSimilarProperties(propertyId, request, page, pageSize);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Similar properties fetched",
                "Similar published properties fetched successfully",
                response.getContent(),
                PaginationAdapters.toMeta(response)
        ));
    }
}
