package com.project_x.preference.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.preference.dto.request.SaveUserPropertyPreferenceRequest;
import com.project_x.preference.dto.response.UserPropertyPreferenceResponse;

public interface UserPropertyPreferenceService {

    UserPropertyPreferenceResponse save(
            SaveUserPropertyPreferenceRequest request,
            AuthenticationIdentity authenticationIdentity
    );

    UserPropertyPreferenceResponse fetch(
            AuthenticationIdentity authenticationIdentity
    );

    UserPropertyPreferenceResponse skip(
            AuthenticationIdentity authenticationIdentity
    );
}
