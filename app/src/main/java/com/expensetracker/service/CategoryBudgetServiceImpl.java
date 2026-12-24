package com.expensetracker.service;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import com.expensetracker.entity.CategoryBudgetEntity;
import com.expensetracker.entity.CategoryEntity;
import com.expensetracker.exception.ConflictException;
import com.expensetracker.exception.NotFoundException;
import com.expensetracker.repository.CategoryBudgetRepository;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.CategoryTotal;
import com.expensetracker.repository.ReportRepository;
import com.expensetracker.security.CurrentUser;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Category budgets. Same shape as the overall ones; {@code set} is not @Transactional for the same reason. */
@Service
@RequiredArgsConstructor
class CategoryBudgetServiceImpl implements CategoryBudgetService {

	private final CurrentUser currentUser;
	private final CategoryBudgetRepository categoryBudgetRepository;
	private final CategoryRepository categoryRepository;
	private final ReportRepository reportRepository;

	@Override
	public BudgetDto set(UUID categoryId, SetBudgetRequest request) {
		UUID userId = currentUser.currentUserId().value();
		requireOwnCategory(userId, categoryId);
		CategoryBudgetEntity budget = categoryBudgetRepository
				.findByUserIdAndCategoryIdAndCurrency(userId, categoryId, request.currency())
				.orElseGet(() -> CategoryBudgetEntity.builder()
						.id(UUID.randomUUID())
						.userId(userId)
						.categoryId(categoryId)
						.currency(request.currency())
						.build());
		budget.setLimitAmount(request.limitAmount());
		try {
			return toDto(categoryBudgetRepository.saveAndFlush(budget));
		}
		catch (DataIntegrityViolationException e) {
			throw new ConflictException("BUDGET_CONFLICT", "The budget was created at the same time, try again");
		}
	}

	@Override
	@Transactional
	public void delete(UUID categoryId, String currency) {
		UUID userId = currentUser.currentUserId().value();
		if (categoryBudgetRepository.deleteByUserIdAndCategoryIdAndCurrency(userId, categoryId, currency) == 0) {
			throw new NotFoundException("Budget not found");
		}
	}

	@Override
	public BudgetStatusReportDto status(YearMonth month, String zone) {
		UUID userId = currentUser.currentUserId().value();
		MonthWindow window = MonthWindow.of(month, zone);

		// Confirmed spending per (category, currency). Rows with no category can't match any budget, so skip them.
		Map<SpendKey, BigDecimal> spent = reportRepository
				.confirmedTotalsByCategory(userId, window.from(), window.to()).stream()
				.filter(row -> row.getCategoryId() != null)
				.collect(Collectors.toMap(row -> new SpendKey(row.getCategoryId(), row.getCurrency()),
						CategoryTotal::getTotal));

		// One query for every category (deleted ones too), so names and the deleted flag are a map lookup.
		Map<UUID, CategoryEntity> categories = categoryRepository.findByUserId(userId).stream()
				.collect(Collectors.toMap(CategoryEntity::getId, Function.identity()));

		// Loop over the BUDGETS, so a budget with no spending still shows (spent 0).
		List<BudgetStatusDto> budgets = categoryBudgetRepository.findByUserId(userId).stream()
				.filter(budget -> {
					CategoryEntity category = categories.get(budget.getCategoryId());
					return category != null && category.getDeletedAt() == null; // skip deleted categories
				})
				.map(budget -> BudgetStatusCalculator.status(
						budget.getCategoryId(),
						categories.get(budget.getCategoryId()).getName(),
						budget.getCurrency(),
						budget.getLimitAmount(),
						spent.getOrDefault(new SpendKey(budget.getCategoryId(), budget.getCurrency()), BigDecimal.ZERO)))
				.sorted(Comparator.comparing(BudgetStatusDto::categoryName).thenComparing(BudgetStatusDto::currency))
				.toList();

		return new BudgetStatusReportDto(month, window.zone(), window.from(), window.to(), budgets);
	}

	/** A spending bucket is identified by BOTH the category and the currency. */
	private record SpendKey(UUID categoryId, String currency) {
	}

	/** Missing, deleted and someone else's category all give the same 404. */
	private void requireOwnCategory(UUID userId, UUID categoryId) {
		categoryRepository.findByIdAndUserIdAndDeletedAtIsNull(categoryId, userId)
				.orElseThrow(() -> new NotFoundException("Category not found"));
	}

	private static BudgetDto toDto(CategoryBudgetEntity budget) {
		return BudgetDto.builder()
				.id(budget.getId())
				.categoryId(budget.getCategoryId())
				.currency(budget.getCurrency())
				.limitAmount(budget.getLimitAmount())
				.createdAt(budget.getCreatedAt())
				.updatedAt(budget.getUpdatedAt())
				.build();
	}

}
