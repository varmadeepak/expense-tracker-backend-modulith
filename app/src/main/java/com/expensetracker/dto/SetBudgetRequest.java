package com.expensetracker.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** Input for setting a monthly limit. Creates the budget, or changes its limit if one exists for the currency. */
public record SetBudgetRequest(
		@NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code") String currency,
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal limitAmount) {
}
