package com.expensetracker.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Builder;

/** A stored budget. {@code categoryId} is null for the overall budget. */
@Builder
public record BudgetDto(
		UUID id,
		UUID categoryId,
		String currency,
		BigDecimal limitAmount,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}
