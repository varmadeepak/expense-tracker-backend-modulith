package com.expensetracker.security;

import java.util.UUID;

/**
 * Identifies the owner of data. Every query filters by this.
 * <p>
 * TODO: null check, factory methods.
 */
public record UserId(UUID value) {
}
