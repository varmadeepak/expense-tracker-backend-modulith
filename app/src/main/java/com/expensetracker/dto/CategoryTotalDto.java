package com.expensetracker.dto;

import java.math.BigDecimal;
import java.util.UUID;

/** Confirmed spending in one category and currency. {@code categoryId} is null for "Uncategorized". */
public record CategoryTotalDto(
		UUID categoryId,
		String categoryName,
		UUID parentId,
		String currency,
		BigDecimal total,
		long count) {
}
