package com.expensetracker.dto;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

/** A month's totals, with the exact window that was used ({@code from} inclusive, {@code to} exclusive). */
public record MonthlyReportDto(
		YearMonth month,
		String zone,
		OffsetDateTime from,
		OffsetDateTime to,
		List<CurrencyTotalDto> totals) {
}
