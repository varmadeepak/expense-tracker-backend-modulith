/**
 * Read-side summaries: monthly totals, totals by category and date range.
 * <p>
 * Reads transaction data only through {@code transaction.api}; never touches transaction tables directly.
 */
@ApplicationModule(displayName = "Insights", allowedDependencies = { "common", "transaction :: api" })
package com.expensetracker.insights;

import org.springframework.modulith.ApplicationModule;
