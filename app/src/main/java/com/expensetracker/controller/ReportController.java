package com.expensetracker.controller;

import com.expensetracker.dto.CategoryReportDto;
import com.expensetracker.dto.MonthlyReportDto;
import com.expensetracker.dto.RangeReportDto;
import com.expensetracker.service.ReportService;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
class ReportController {

	private final ReportService reportService;

	/** e.g. /api/reports/monthly?month=2026-12&zone=Asia/Kolkata */
	@GetMapping("/monthly")
	MonthlyReportDto monthly(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
			@RequestParam(required = false) String zone) {
		return reportService.monthly(month, zone);
	}

	/** e.g. /api/reports/summary?from=2026-12-05T00:00:00Z&to=2026-12-11T00:00:00Z (to is exclusive) */
	@GetMapping("/summary")
	RangeReportDto summary(
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
			@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
		return reportService.summary(from, to);
	}

	@GetMapping("/by-category")
	CategoryReportDto byCategory(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
			@RequestParam(required = false) String zone) {
		return reportService.byCategory(month, zone);
	}

}
