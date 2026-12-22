package com.expensetracker.common.paging;

import java.util.List;
import lombok.Builder;

/**
 * One page of results, in a JSON shape we own. Used instead of Spring Data's {@code Page}, whose
 * serialized form is a library detail that can change between versions and exposes internals
 * (pageable, sort, offset, ...).
 *
 * @param items      the rows on this page
 * @param page       zero-based page index that was requested
 * @param size       page size that was requested
 * @param totalItems number of rows matching the query across all pages
 * @param totalPages number of pages at this size
 */
@Builder
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {
}
