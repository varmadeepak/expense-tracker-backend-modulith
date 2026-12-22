package com.expensetracker.dto;

import com.expensetracker.entity.CaptureSource;
import com.expensetracker.entity.PaymentMethod;
import com.expensetracker.entity.TransactionStatus;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Builder;

/** What API callers get back. The JPA entity is never returned directly. */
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
