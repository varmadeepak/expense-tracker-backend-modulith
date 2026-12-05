package com.expensetracker.common.identity;

import java.util.UUID;

/**
 * Identifies the owner of data. Every module filters by this.
 * <p>
 * TODO: null check, factory methods.
 */
public record UserId(UUID value) {
}
