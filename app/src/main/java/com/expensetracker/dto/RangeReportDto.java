package com.expensetracker.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** Totals for a free date range ({@code from} inclusive, {@code to} exclusive). */
public record RangeReportDto(
		OffsetDateTime from,
		OffsetDateTime to,
		List<CurrencyTotalDto> totals) {
}
