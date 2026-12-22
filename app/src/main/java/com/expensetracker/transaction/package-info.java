/**
 * Core ledger: transactions, categories, status state machine, budgets.
 * <p>
 * Other modules may only use {@code transaction.api}. Everything in {@code transaction.internal} is private.
 * Owns the {@code transactions} table (see schema.sql).
 */
@ApplicationModule(displayName = "Transaction", allowedDependencies = "common")
package com.expensetracker.transaction;

import org.springframework.modulith.ApplicationModule;
