package com.expensetracker.service;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.entity.UserBudgetEntity;
import com.expensetracker.exception.ConflictException;
import com.expensetracker.exception.NotFoundException;
import com.expensetracker.repository.ReportRepository;
import com.expensetracker.repository.StatusTotal;
import com.expensetracker.repository.StatusTotal;
import com.expensetracker.repository.UserBudgetRepository;
import com.expensetracker.security.CurrentUser;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Set;

/**
 * Overall budgets. {@code set} is deliberately not @Transactional, like category create: the unique
 * constraint is the real guard, and a violation is caught here (outside any transaction) and turned into a 409.
 */
@Service
@RequiredArgsConstructor
class UserBudgetServiceImpl implements UserBudgetService {

	private final CurrentUser currentUser;
	private final UserBudgetRepository userBudgetRepository;
	private final ReportRepository reportRepository;

	@Override
	public BudgetDto set(SetBudgetRequest request) {
		UUID userId = currentUser.currentUserId().value();
		UserBudgetEntity budget = userBudgetRepository.findByUserIdAndCurrency(userId, request.currency())
				.orElseGet(() -> UserBudgetEntity.builder()
						.id(UUID.randomUUID())
						.userId(userId)
						.currency(request.currency())
						.build());
		budget.setLimitAmount(request.limitAmount());
		try {
			return toDto(userBudgetRepository.saveAndFlush(budget));
		}
		catch (DataIntegrityViolationException e) {
			throw new ConflictException("BUDGET_CONFLICT", "The budget was created at the same time, try again");
		}
	}

	@Override
	@Transactional
	public void delete(String currency) {
		if (userBudgetRepository.deleteByUserIdAndCurrency(currentUser.currentUserId().value(), currency) == 0) {
			throw new NotFoundException("Budget not found");
		}
	}

	@Override
	public BudgetStatusReportDto status(YearMonth month, String zone) {
		UUID userId = currentUser.currentUserId().value();
		MonthWindow window = MonthWindow.of(month, zone);

		// Confirmed spending per currency. Only one status is asked for, so there is one row per currency.
		Map<String, BigDecimal> spentByCurrency = reportRepository
				.totalsByCurrencyAndStatus(userId, Set.of(TransactionStatus.CONFIRMED), window.from(), window.to())
				.stream()
				.collect(Collectors.toMap(StatusTotal::getCurrency, StatusTotal::getTotal));

		// Loop over the BUDGETS, not the spending: a budget with no spending still shows (spent 0), and
		// spending in a currency without a budget is simply never looked up.
		List<BudgetStatusDto> budgets = userBudgetRepository.findByUserIdOrderByCurrencyAsc(userId).stream()
				.map(budget -> BudgetStatusCalculator.status(null, null, budget.getCurrency(), budget.getLimitAmount(),
						spentByCurrency.getOrDefault(budget.getCurrency(), BigDecimal.ZERO)))
				.toList();

		return new BudgetStatusReportDto(month, window.zone(), window.from(), window.to(), budgets);
	}

	private static BudgetDto toDto(UserBudgetEntity budget) {
		return BudgetDto.builder()
				.id(budget.getId())
				.currency(budget.getCurrency())
				.limitAmount(budget.getLimitAmount())
				.createdAt(budget.getCreatedAt())
				.updatedAt(budget.getUpdatedAt())
				.build();
	}

}
