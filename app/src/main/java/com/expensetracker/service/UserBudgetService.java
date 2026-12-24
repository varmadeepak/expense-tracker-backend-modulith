package com.expensetracker.service;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import java.time.YearMonth;

/** The overall monthly budget (one limit per currency). No method takes a userId: the owner comes from CurrentUser. */
public interface UserBudgetService {

	/**
	 * Creates the budget for the currency, or changes its limit if one exists.
	 *
	 * @throws com.expensetracker.exception.ConflictException {@code BUDGET_CONFLICT} if two requests created it at once
	 */
	BudgetDto set(SetBudgetRequest request);

	/** @throws com.expensetracker.exception.NotFoundException if there is no budget in that currency */
	void delete(String currency);

	/** Every overall budget compared with that month's CONFIRMED spending, ordered by currency. */
	BudgetStatusReportDto status(YearMonth month, String zone);

}
