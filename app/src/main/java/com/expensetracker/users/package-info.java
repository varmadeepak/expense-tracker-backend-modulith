/**
 * Accounts and authentication (Phase 3): sign-up, login, tokens.
 * <p>
 * Provides the real {@link com.expensetracker.common.identity.CurrentUser} implementation.
 * Owns its tables (see schema.sql).
 */
@ApplicationModule(displayName = "Users", allowedDependencies = "common")
package com.expensetracker.users;

import org.springframework.modulith.ApplicationModule;
