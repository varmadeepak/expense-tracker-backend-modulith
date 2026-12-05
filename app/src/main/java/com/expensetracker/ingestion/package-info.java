/**
 * Capture candidates from alerts/shared text, parse them, and run the review inbox (Phase 2).
 * <p>
 * Confirming a candidate creates a transaction through {@code transaction.api}, exactly once.
 * Owns tables prefixed {@code ingestion_}.
 */
@ApplicationModule(displayName = "Ingestion", allowedDependencies = { "common", "transaction :: api" })
package com.expensetracker.ingestion;

import org.springframework.modulith.ApplicationModule;
