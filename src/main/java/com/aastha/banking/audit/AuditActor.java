package com.aastha.banking.audit;

import java.util.UUID;

/** Who performed an audited action. {@code userId} is null for unknown actors (e.g. failed login). */
public record AuditActor(UUID userId, String username, String role) {

	public static AuditActor system() {
		return new AuditActor(null, "system", null);
	}

}
