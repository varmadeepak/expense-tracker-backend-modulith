package com.expensetracker.dto;

import java.math.BigDecimal;

/** Totals for one currency. Confirmed is the headline figure; pending is shown beside it, never added to it. */
public record CurrencyTotalDto(
		String currency,
		BigDecimal confirmedTotal,
		long confirmedCount,
		BigDecimal pendingTotal,
		long pendingCount) {
}
