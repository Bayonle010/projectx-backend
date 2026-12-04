-- Allows a reviewer to create a new review after soft-deleting the previous
-- one, while still preventing more than one ACTIVE review per property.
-- Run once in every existing PostgreSQL environment before deploying the
-- matching application change.

BEGIN;

ALTER TABLE property_reviews
    DROP CONSTRAINT IF EXISTS uk_property_review_listing_reviewer;

DROP INDEX IF EXISTS uk_property_review_listing_reviewer;
DROP INDEX IF EXISTS uk_property_review_active_listing_reviewer;

CREATE UNIQUE INDEX IF NOT EXISTS uk_property_review_non_deleted_listing_reviewer
    ON property_reviews (listing_id, reviewer_id)
    WHERE status <> 'DELETED';

COMMIT;
