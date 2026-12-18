package com.project_x.savedproperty.dto;

import com.project_x.listing.dto.projection.PropertyCardProjection;

import java.time.Instant;
import java.util.UUID;

/** Bookmark metadata together with the public listing card fields. */
public interface SavedPropertyCardProjection extends PropertyCardProjection {
    UUID getSavedPropertyId();
    Instant getSavedAt();
}
