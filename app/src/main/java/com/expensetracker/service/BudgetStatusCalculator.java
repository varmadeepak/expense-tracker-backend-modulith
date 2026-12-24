package com.expensetracker.service;

import com.expensetracker.dto.BudgetStatusDto;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

/**
 * The arithmetic of "spent vs limit" (ADR 006). Pure maths, no database: given a limit and what was spent,
 * work out what is left. Shared by the overall and the category budgets.
 */
final class BudgetStatusCalculator {

	private BudgetStatusCalculator() {
	}

	/**
	 * Rules (ADR 006):
	 * <ul>
	 * <li>remaining = limit - spent. It is negative when over the limit.</li>
	 * <li>percentUsed = spent / limit * 100, one decimal place, rounded HALF_UP (500 of 1000 -> 50.0).
	 *     limit is always > 0 (the DB checks it), so there is no division by zero.</li>
	 * <li>overLimit is true only when spent is strictly greater than limit (spent == limit is not over).</li>
	 * <li>Compare BigDecimals with compareTo, never equals (1000 vs 1000.0000).</li>
	 * </ul>
	 *
	 * @param categoryId   null for the overall budget
	 * @param categoryName null for the overall budget
	 */
	static BudgetStatusDto status(UUID categoryId, String categoryName, String currency, BigDecimal limit,
			BigDecimal spent) {
		BigDecimal remaining = limit.subtract(spent);
		BigDecimal percentUsed = spent.multiply(BigDecimal.valueOf(100)).divide(limit, 1, RoundingMode.HALF_UP);
		boolean overLimit = spent.compareTo(limit) > 0;
		return new BudgetStatusDto(categoryId, categoryName, currency, limit, spent, remaining, percentUsed, overLimit);
	}

}
