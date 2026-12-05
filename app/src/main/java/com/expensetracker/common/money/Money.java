package com.expensetracker.common.money;

import java.math.BigDecimal;
import java.util.Currency;

/**
 * An amount in a currency. Never use double, float or String for money.
 * <p>
 * TODO: validation (scale, non-null), arithmetic that rejects mismatched currencies.
 */
public record Money(BigDecimal amount, Currency currency) {
}
