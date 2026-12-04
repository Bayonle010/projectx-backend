package com.project_x.listing.dto.projection;

import java.util.UUID;

/**
 * Minimal listing-to-amenity pair used to batch-load amenity IDs without
 * fetching Amenity entities or duplicating listing feature rows.
 */
public interface ListingAmenityReferenceProjection {

    UUID getListingId();

    UUID getAmenityId();
}
