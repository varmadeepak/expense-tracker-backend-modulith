package com.expensetracker.controller;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import com.expensetracker.service.CategoryBudgetService;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Monthly budgets per category: /api/budgets/categories */
@RestController
@RequestMapping("/api/budgets/categories")
@RequiredArgsConstructor
class CategoryBudgetController {

	private final CategoryBudgetService categoryBudgetService;

	/** Create or change the limit of a category for a currency. */
	@PutMapping("/{categoryId}")
	BudgetDto set(@PathVariable UUID categoryId, @Valid @RequestBody SetBudgetRequest request) {
		return categoryBudgetService.set(categoryId, request);
	}

	@DeleteMapping("/{categoryId}")
	ResponseEntity<Void> delete(@PathVariable UUID categoryId, @RequestParam String currency) {
		categoryBudgetService.delete(categoryId, currency);
		return ResponseEntity.noContent().build();
	}

	/** e.g. /api/budgets/categories?month=2026-12&zone=Asia/Kolkata */
	@GetMapping
	BudgetStatusReportDto status(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
			@RequestParam(required = false) String zone) {
		return categoryBudgetService.status(month, zone);
	}

}
