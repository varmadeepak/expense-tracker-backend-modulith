package com.expensetracker.transaction.api;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Builder;

/** What callers (HTTP clients and other modules) get back. The JPA entity never leaves the module. */
@Builder
public record TransactionDto(
		UUID id,
		BigDecimal amount,
		String currency,
		OffsetDateTime occurredAt,
		String merchant,
		PaymentMethod paymentMethod,
		CaptureSource captureSource,
		TransactionStatus status,
		UUID categoryId,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}
