package com.expensetracker.service;

import com.expensetracker.dto.CategoryReportDto;
import com.expensetracker.dto.MonthlyReportDto;
import com.expensetracker.dto.RangeReportDto;
import java.time.OffsetDateTime;
import java.time.YearMonth;

/**
 * Read-only reports (ADR 005). Like the other services, no method takes a userId: the owner always
 * comes from CurrentUser.
 */
public interface ReportService {

	/**
	 * Totals per currency for a calendar month in the given zone.
	 *
	 * @param zone an IANA zone name such as {@code Asia/Kolkata}; null means UTC
	 * @throws com.expensetracker.exception.ValidationFailedException if the zone is unknown
	 */
	MonthlyReportDto monthly(YearMonth month, String zone);

	/**
	 * Totals per currency for {@code from <= occurredAt < to}.
	 *
	 * @throws com.expensetracker.exception.ValidationFailedException if {@code from >= to} or the range is
	 *         longer than 366 days
	 */
	RangeReportDto summary(OffsetDateTime from, OffsetDateTime to);

	/** Confirmed spending per category and currency for a month in the given zone. */
	CategoryReportDto byCategory(YearMonth month, String zone);

}
