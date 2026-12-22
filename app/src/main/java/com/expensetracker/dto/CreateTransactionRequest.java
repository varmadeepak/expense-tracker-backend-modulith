package com.expensetracker.dto;

import com.expensetracker.entity.PaymentMethod;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Builder;

/**
 * Input for creating a transaction. Note: no userId here, the owner always comes from CurrentUser.
 */
@Builder
public record CreateTransactionRequest(
		@NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal amount,
		@NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code") String currency,
		@NotNull OffsetDateTime occurredAt,
		@Size(max = 255) String merchant,
		@NotNull PaymentMethod paymentMethod,
		UUID categoryId) {
}
