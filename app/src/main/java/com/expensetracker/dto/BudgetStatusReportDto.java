package com.expensetracker.dto;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

/** The budgets of one kind with the month window that was used ({@code from} inclusive, {@code to} exclusive). */
public record BudgetStatusReportDto(
		YearMonth month,
		String zone,
		OffsetDateTime from,
		OffsetDateTime to,
		List<BudgetStatusDto> budgets) {
}
