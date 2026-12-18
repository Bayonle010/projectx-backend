package com.project_x.listing.dto.projection;

import java.util.UUID;

/** Minimal cover-image data required by property cards. */
public interface PropertyCoverProjection {
    UUID getListingId();
    String getUrl();
}
