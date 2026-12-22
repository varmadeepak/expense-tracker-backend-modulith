package com.expensetracker.users.internal;

import com.expensetracker.common.error.ValidationFailedException;
import com.expensetracker.common.identity.CurrentUser;
import com.expensetracker.common.identity.UserId;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * TEMPORARY, DEV ONLY: decides "who is calling" until real login exists (Phase 3).
 * <p>
 * Uses the {@code X-Dev-User} header if present, otherwise the default user from
 * {@code application-dev.properties}. Trusting a header is insecure, which is why this bean only exists
 * in the {@code dev} profile: without it there is no CurrentUser at all and the app refuses to start.
 * <p>
 * Phase 3: delete this class and add a token-based CurrentUser in this module.
 */
@Component
@Profile("dev")
class DevCurrentUser implements CurrentUser {

	static final String HEADER = "X-Dev-User";

	private final UserId defaultUser;

	DevCurrentUser(@Value("${dev.current-user.default-id}") UUID defaultUserId) {
		this.defaultUser = new UserId(defaultUserId);
	}

	@Override
	public UserId currentUserId() {
		// Spring stores the current request in a ThreadLocal; null when not inside an HTTP request.
		if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
			return defaultUser;
		}
		String header = attributes.getRequest().getHeader(HEADER);
		if (header == null || header.isBlank()) {
			return defaultUser;
		}
		try {
			return new UserId(UUID.fromString(header.trim()));
		}
		catch (IllegalArgumentException ex) {
			throw new ValidationFailedException(HEADER + " header must be a UUID");
		}
	}

}
