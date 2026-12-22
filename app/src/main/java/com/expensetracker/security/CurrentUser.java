package com.expensetracker.security;

/**
 * The only way the app learns who is calling. Never take a user id from the request.
 * <p>
 * Implementations: a dev-profile-only stub now; the token-based one in Phase 3.
 */
public interface CurrentUser {

	UserId currentUserId();

}
