package com.project_x.core.paginationhelper;

import java.util.List;

/** One page of a cursor-paginated list. */
public record CursorPage<T>(
        List<T> items,
        CursorPaginationMeta meta
) {
}
