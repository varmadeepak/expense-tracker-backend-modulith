package com.expensetracker.service;

import com.expensetracker.dto.CategoryReportDto;
import com.expensetracker.dto.CategoryTotalDto;
import com.expensetracker.dto.CurrencyTotalDto;
import com.expensetracker.dto.MonthlyReportDto;
import com.expensetracker.dto.RangeReportDto;
import com.expensetracker.entity.CategoryEntity;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.exception.ValidationFailedException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.CategoryTotal;
import com.expensetracker.repository.ReportRepository;
import com.expensetracker.repository.StatusTotal;
import com.expensetracker.security.CurrentUser;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Builds reports from the aggregate queries. The sums are done in SQL; this class only picks the window
 * and arranges the rows into the response shape.
 */
@Service
@RequiredArgsConstructor
class ReportServiceImpl implements ReportService {

	/** Longest range a summary may cover. Keeps one request from scanning a user's whole history. */
	static final Duration MAX_RANGE = Duration.ofDays(366);
	/** ZoneId.of("UTC"), not ZoneOffset.UTC, whose id is "Z" in the response. */
	static final ZoneId UTC = ZoneId.of("UTC");
	static final String UNCATEGORIZED = "Uncategorized";

	private final CurrentUser currentUser;
	private final ReportRepository reportRepository;
	private final CategoryRepository categoryRepository;

	@Override
	public MonthlyReportDto monthly(YearMonth month, String zone) {
		ZoneId zoneId = parseZone(zone);
		OffsetDateTime from = startOfMonth(month, zoneId);
		OffsetDateTime to = startOfMonth(month.plusMonths(1), zoneId);
		return new MonthlyReportDto(month, zoneId.getId(), from, to, currencyTotals(from, to));
	}

	@Override
	public RangeReportDto summary(OffsetDateTime from, OffsetDateTime to) {
		if (!from.isBefore(to)) {
			throw new ValidationFailedException("'from' must be before 'to'");
		}
		if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
			throw new ValidationFailedException("The range cannot be longer than 366 days");
		}
		return new RangeReportDto(from, to, currencyTotals(from, to));
	}

	@Override
	public CategoryReportDto byCategory(YearMonth month, String zone) {
		UUID userId = currentUser.currentUserId().value();
		ZoneId zoneId = parseZone(zone);
		OffsetDateTime from = startOfMonth(month, zoneId);
		OffsetDateTime to = startOfMonth(month.plusMonths(1), zoneId);

		List<CategoryTotal> rows = reportRepository.confirmedTotalsByCategory(userId, from, to);
		// One query for all names (deleted categories included), not one per row.
		Map<UUID, CategoryEntity> categories = categoryRepository.findByUserId(userId).stream()
				.collect(Collectors.toMap(CategoryEntity::getId, Function.identity()));

		List<CategoryTotalDto> result = rows.stream()
				.map(row -> toCategoryDto(row, categories.get(row.getCategoryId())))
				.sorted(Comparator.comparing(CategoryTotalDto::currency)
						.thenComparing(CategoryTotalDto::categoryName))
				.toList();
		return new CategoryReportDto(month, zoneId.getId(), from, to, result);
	}

	/** One entry per currency that has any CONFIRMED or PENDING row, alphabetical. */
	private List<CurrencyTotalDto> currencyTotals(OffsetDateTime from, OffsetDateTime to) {
		UUID userId = currentUser.currentUserId().value();
		List<StatusTotal> rows = reportRepository.totalsByCurrencyAndStatus(userId,
				Set.of(TransactionStatus.CONFIRMED, TransactionStatus.PENDING), from, to);

		Map<String, Map<TransactionStatus, StatusTotal>> byCurrency = new TreeMap<>();
		for (StatusTotal row : rows) {
			byCurrency.computeIfAbsent(row.getCurrency(), c -> new java.util.EnumMap<>(TransactionStatus.class))
					.put(row.getStatus(), row);
		}
		return byCurrency.entrySet().stream().map(entry -> {
			StatusTotal confirmed = entry.getValue().get(TransactionStatus.CONFIRMED);
			StatusTotal pending = entry.getValue().get(TransactionStatus.PENDING);
			return new CurrencyTotalDto(entry.getKey(),
					confirmed == null ? BigDecimal.ZERO : confirmed.getTotal(),
					confirmed == null ? 0 : confirmed.getCount(),
					pending == null ? BigDecimal.ZERO : pending.getTotal(),
					pending == null ? 0 : pending.getCount());
		}).toList();
	}

	private static CategoryTotalDto toCategoryDto(CategoryTotal row, CategoryEntity category) {
		if (row.getCategoryId() == null) {
			return new CategoryTotalDto(null, UNCATEGORIZED, null, row.getCurrency(), row.getTotal(), row.getCount());
		}
		return new CategoryTotalDto(row.getCategoryId(), category.getName(), category.getParentId(),
				row.getCurrency(), row.getTotal(), row.getCount());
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
