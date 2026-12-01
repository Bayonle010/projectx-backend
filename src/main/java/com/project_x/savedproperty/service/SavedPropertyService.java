package com.project_x.savedproperty.service;

import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.savedproperty.dto.SavedPropertyResponse;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface SavedPropertyService {

    SavedPropertyResponse save(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    );

    void remove(
            UUID propertyId,
            AuthenticationIdentity authenticationIdentity
    );

    Page<SavedPropertyResponse> fetch(
            Long page,
            Long pageSize,
            AuthenticationIdentity authenticationIdentity
    );
}
