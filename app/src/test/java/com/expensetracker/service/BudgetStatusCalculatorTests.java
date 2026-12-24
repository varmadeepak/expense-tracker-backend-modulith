package com.expensetracker.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.expensetracker.dto.BudgetStatusDto;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** The arithmetic of spent vs limit, with no Spring and no database. */
class BudgetStatusCalculatorTests {

	static BudgetStatusDto status(String limit, String spent) {
		return BudgetStatusCalculator.status(null, null, "INR", new BigDecimal(limit), new BigDecimal(spent));
	}

	@Test
	void halfUsed() {
		BudgetStatusDto s = status("1000", "500");
		assertThat(s.remaining()).isEqualByComparingTo("500");
		assertThat(s.percentUsed()).isEqualByComparingTo("50.0");
		assertThat(s.overLimit()).isFalse();
	}

	@Test
	void percentIsRoundedHalfUpToOneDecimal() {
		assertThat(status("1000", "333").percentUsed()).isEqualByComparingTo("33.3");
		assertThat(status("10000", "3335").percentUsed()).isEqualByComparingTo("33.4"); // 33.35 rounds up
		assertThat(status("1000", "667").percentUsed()).isEqualByComparingTo("66.7");
	}

	@Test
	void nothingSpent() {
		BudgetStatusDto s = status("1000", "0");
		assertThat(s.remaining()).isEqualByComparingTo("1000");
		assertThat(s.percentUsed()).isEqualByComparingTo("0.0");
		assertThat(s.overLimit()).isFalse();
	}

	@Test
	void exactlyAtTheLimitIsNotOver() {
		BudgetStatusDto s = status("1000", "1000.0000"); // scale differs on purpose
		assertThat(s.remaining()).isEqualByComparingTo("0");
		assertThat(s.percentUsed()).isEqualByComparingTo("100.0");
		assertThat(s.overLimit()).isFalse();
	}

	@Test
	void overTheLimitHasNegativeRemaining() {
		BudgetStatusDto s = status("1000", "1200");
		assertThat(s.remaining()).isEqualByComparingTo("-200");
		assertThat(s.percentUsed()).isEqualByComparingTo("120.0");
		assertThat(s.overLimit()).isTrue();
	}

}
