package com.expensetracker.controller;

import com.expensetracker.dto.BudgetDto;
import com.expensetracker.dto.BudgetStatusReportDto;
import com.expensetracker.dto.SetBudgetRequest;
import com.expensetracker.service.UserBudgetService;
import jakarta.validation.Valid;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The overall monthly budget: /api/budgets/overall */
@RestController
@RequestMapping("/api/budgets/overall")
@RequiredArgsConstructor
class UserBudgetController {

	private final UserBudgetService userBudgetService;

	/** Create or change the limit for a currency. */
	@PutMapping
	BudgetDto set(@Valid @RequestBody SetBudgetRequest request) {
		return userBudgetService.set(request);
	}

	@DeleteMapping
	ResponseEntity<Void> delete(@RequestParam String currency) {
		userBudgetService.delete(currency);
		return ResponseEntity.noContent().build();
	}

	/** e.g. /api/budgets/overall?month=2026-12&zone=Asia/Kolkata */
	@GetMapping
	BudgetStatusReportDto status(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
			@RequestParam(required = false) String zone) {
		return userBudgetService.status(month, zone);
	}

}
