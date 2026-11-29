package com.icc.common.page;

import java.util.List;

/**
 * The shape of every list endpoint: the items of one page plus the total count (ARCHITECTURE, conventions).
 */
public record PageResponse<T>(List<T> items, long total, int page, int size) {
}
