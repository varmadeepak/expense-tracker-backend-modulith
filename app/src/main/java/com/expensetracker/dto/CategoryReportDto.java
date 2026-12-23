package com.expensetracker.dto;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;

public record CategoryReportDto(
		YearMonth month,
		String zone,
		OffsetDateTime from,
		OffsetDateTime to,
		List<CategoryTotalDto> categories) {
}
