package com.project_x.core.paginationhelper;

/**
 * Metadata for cursor (keyset) pagination. Send nextCursor back unchanged as
 * the cursor parameter to load the next page; it is null on the last page.
 */
public record CursorPaginationMeta(
        int limit,
        int currentCount,
        boolean hasMore,
        String nextCursor
) {
}
