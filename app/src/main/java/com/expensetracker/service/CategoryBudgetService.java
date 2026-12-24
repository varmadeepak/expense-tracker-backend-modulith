package com.expensetracker.service;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import java.time.YearMonth;
import java.util.UUID;

/** Monthly budgets per category. No method takes a userId: the owner comes from CurrentUser. */
public interface CategoryBudgetService {

	/**
	 * Creates the category's budget for the currency, or changes its limit if one exists.
	 *
	 * @throws com.expensetracker.exception.NotFoundException if the category is missing, deleted or not the caller's
	 * @throws com.expensetracker.exception.ConflictException {@code BUDGET_CONFLICT} if two requests created it at once
	 */
	BudgetDto set(UUID categoryId, SetBudgetRequest request);

	/** @throws com.expensetracker.exception.NotFoundException if there is no such budget */
	void delete(UUID categoryId, String currency);

	/**
	 * Every category budget compared with that month's CONFIRMED spending in the category, ordered by
	 * category name, then currency. Budgets whose category was deleted are left out.
	 */
	BudgetStatusReportDto status(YearMonth month, String zone);

}
