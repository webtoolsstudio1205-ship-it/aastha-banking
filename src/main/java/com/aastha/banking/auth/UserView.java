package com.aastha.banking.auth;

import java.time.Instant;
import java.util.UUID;

/** Safe projection of an operator account; never includes the password hash. */
public record UserView(UUID id, String username, String role, boolean enabled, Instant createdAt, Instant updatedAt) {

	static UserView from(AppUser user) {
		return new UserView(user.getId(), user.getUsername(), user.getRole().name(), user.isEnabled(),
				user.getCreatedAt(), user.getUpdatedAt());
	}

}
