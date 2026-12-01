package com.project_x.savedproperty.controller;

import com.project_x.core.paginationhelper.PaginationAdapters;
import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.savedproperty.dto.SavedPropertyResponse;
import com.project_x.savedproperty.service.SavedPropertyService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/saved-properties")
@RequiredArgsConstructor
public class SavedPropertyController {

    private final SavedPropertyService savedPropertyService;

    @PostMapping("/{propertyId}")
    public ResponseEntity<ApiResponse> save(
            @PathVariable UUID propertyId,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        SavedPropertyResponse response = savedPropertyService.save(propertyId, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(0, "Property saved", "Property added to saved properties", response, null));
    }

    @DeleteMapping("/{propertyId}")
    public ResponseEntity<ApiResponse> remove(
            @PathVariable UUID propertyId,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        savedPropertyService.remove(propertyId, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(0, "Saved property removed", "Property removed from saved properties", null, null));
    }

    @GetMapping
    public ResponseEntity<ApiResponse> fetch(
            @RequestParam(defaultValue = "1") Long page,
            @RequestParam(defaultValue = "20") Long pageSize,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        Page<SavedPropertyResponse> response = savedPropertyService.fetch(page, pageSize, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Saved properties fetched",
                "Saved properties fetched successfully",
                response.getContent(),
                PaginationAdapters.toMeta(response)
        ));
    }
}
