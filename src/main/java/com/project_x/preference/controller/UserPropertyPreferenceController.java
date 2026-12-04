package com.project_x.preference.controller;

import com.project_x.core.response.ApiResponse;
import com.project_x.core.response.ResponseUtil;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.preference.dto.request.SaveUserPropertyPreferenceRequest;
import com.project_x.preference.dto.response.UserPropertyPreferenceResponse;
import com.project_x.preference.service.UserPropertyPreferenceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/user/property-preferences")
@RequiredArgsConstructor
public class UserPropertyPreferenceController {

    private final UserPropertyPreferenceService preferenceService;

    @PutMapping
    public ResponseEntity<ApiResponse> save(
            @Valid @RequestBody SaveUserPropertyPreferenceRequest request,
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        UserPropertyPreferenceResponse response = preferenceService.save(request, authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Property preferences saved",
                "Property preferences saved successfully",
                response,
                null
        ));
    }

    @GetMapping
    public ResponseEntity<ApiResponse> fetch(
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        UserPropertyPreferenceResponse response = preferenceService.fetch(authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Property preferences fetched",
                "Property preferences fetched successfully",
                response,
                null
        ));
    }

    @PostMapping("/skip")
    public ResponseEntity<ApiResponse> skip(
            @RequestAttribute("AUTH_IDENTITY")
            AuthenticationIdentity authenticationIdentity
    ) {
        UserPropertyPreferenceResponse response = preferenceService.skip(authenticationIdentity);

        return ResponseEntity.ok(ResponseUtil.success(
                0,
                "Property preference onboarding skipped",
                "Property preference onboarding skipped successfully",
                response,
                null
        ));
    }
}
