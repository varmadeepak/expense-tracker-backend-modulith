package com.expensetracker.service;

import com.expensetracker.exception.ValidationFailedException;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * A calendar month as seen from a time zone, as the two instants the queries need: {@code from} inclusive,
 * {@code to} exclusive (the start of the next month, so months have no gaps and no overlaps).
 * Shared by reports and budgets so both mean the same thing by "December".
 */
record MonthWindow(String zone, OffsetDateTime from, OffsetDateTime to) {

	/** ZoneId.of("UTC"), not ZoneOffset.UTC, whose id is "Z" in the response. */
	private static final ZoneId UTC = ZoneId.of("UTC");

	/** @param zone an IANA zone name; null or blank means UTC */
	static MonthWindow of(YearMonth month, String zone) {
		ZoneId zoneId = parseZone(zone);
		return new MonthWindow(zoneId.getId(), startOfMonth(month, zoneId), startOfMonth(month.plusMonths(1), zoneId));
	}

	/** Midnight at the start of the month's first day, in the caller's zone (not UTC converted afterwards). */
	private static OffsetDateTime startOfMonth(YearMonth month, ZoneId zone) {
		return month.atDay(1).atStartOfDay(zone).toOffsetDateTime();
	}

	private static ZoneId parseZone(String zone) {
		if (zone == null || zone.isBlank()) {
			return UTC;
		}
		try {
			return ZoneId.of(zone.strip());
		}
		catch (DateTimeException e) {
			throw new ValidationFailedException("Unknown time zone '" + zone + "'");
		}
	}

}
