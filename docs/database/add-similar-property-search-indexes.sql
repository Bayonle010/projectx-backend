-- Run manually in PostgreSQL/Neon before enabling similar-property traffic.
-- CONCURRENTLY keeps these indexes from blocking normal listing writes.
-- Do not wrap these statements in BEGIN/COMMIT.

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_listings_similar_lga
    ON listings (lga_id, property_type_id, bedroom_count, created_at DESC)
    WHERE status = 'PUBLISHED';

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_listings_similar_state
    ON listings (state_id, property_type_id, bedroom_count, created_at DESC)
    WHERE status = 'PUBLISHED';

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_listings_similar_structure
    ON listings (property_type_id, bedroom_count, created_at DESC)
    WHERE status = 'PUBLISHED';

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_listing_amenities_amenity_listing
    ON listing_amenities (amenity_id, listing_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_listing_amenities_listing_amenity
    ON listing_amenities (listing_id, amenity_id);

ANALYZE listings;
ANALYZE listing_amenities;
