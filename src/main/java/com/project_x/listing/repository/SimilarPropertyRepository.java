package com.project_x.listing.repository;

import java.util.List;
import java.util.UUID;

/** Selects a bounded candidate pool before detailed in-memory ranking. */
public interface SimilarPropertyRepository {

    /**
     * Returns unique published candidate IDs in location-priority order.
     * The source listing itself is never included.
     */
    List<UUID> findCandidateIds(UUID sourcePropertyId);
}
