package com.expensetracker.dto;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * One budget compared with this month's spending. {@code categoryId} and {@code categoryName} are null for
 * the overall budget.
 *
 * @param spent        CONFIRMED spending in the window, in the budget's currency (0 if none)
 * @param remaining    limit minus spent. Negative when over the limit
 * @param percentUsed  spent / limit * 100, one decimal place, rounded half up (50.0, 112.5)
 * @param overLimit    true only when spent is strictly greater than the limit
 */
public record BudgetStatusDto(
		UUID categoryId,
		String categoryName,
		String currency,
		BigDecimal limitAmount,
		BigDecimal spent,
		BigDecimal remaining,
		BigDecimal percentUsed,
		boolean overLimit) {
}
