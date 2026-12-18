package com.aastha.banking.auth;

import java.util.UUID;

/** Principal placed in the SecurityContext for a request with a valid session cookie. */
public record AuthenticatedUser(UUID id, String username, UserRole role) {

	public static AuthenticatedUser from(AppUser user) {
		return new AuthenticatedUser(user.getId(), user.getUsername(), user.getRole());
	}

}
