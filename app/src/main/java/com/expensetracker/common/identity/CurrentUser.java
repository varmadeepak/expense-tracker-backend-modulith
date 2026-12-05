package com.expensetracker.common.identity;

/**
 * The only way a module learns who is calling. Never take a user id from the request.
 * <p>
 * Implementations: a dev-profile-only stub now; the token-based one from the users module in Phase 3.
 */
public interface CurrentUser {

	UserId currentUserId();

}
