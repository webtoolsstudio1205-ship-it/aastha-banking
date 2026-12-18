package com.aastha.banking.audit;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.auth.AuthenticatedUser;
import com.aastha.banking.auth.CurrentUser;

/**
 * Writes rows to the audit trail.
 *
 * <p>{@link #record} joins the caller's transaction, so a money movement and its audit row
 * commit or roll back together. {@link #recordAs} commits independently, which is used for
 * auth events such as failed logins where the surrounding operation ends in an exception.
 */
@Service
public class AuditService {

	private static final int MAX_USERNAME = 80;

	private static final int MAX_DETAIL = 500;

	private final AuditLogRepository logs;

	private final CurrentUser currentUser;

	private final Clock clock;

	public AuditService(AuditLogRepository logs, CurrentUser currentUser, Clock clock) {
		this.logs = logs;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	/** Records the action under the signed-in user, or {@code system} when there is none. */
	@Transactional
	public void record(String action, String entityType, UUID entityId, BigDecimal amount, String currency,
			String detail) {
		AuditActor actor = this.currentUser.get()
			.map((user) -> new AuditActor(user.id(), user.username(), user.role().name()))
			.orElseGet(AuditActor::system);
		save(actor, action, entityType, entityId, amount, currency, detail);
	}

	/** Records the action for an explicit actor in a separate transaction. */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void recordAs(AuditActor actor, String action, String entityType, UUID entityId, BigDecimal amount,
			String currency, String detail) {
		save(actor, action, entityType, entityId, amount, currency, detail);
	}

	private void save(AuditActor actor, String action, String entityType, UUID entityId, BigDecimal amount,
			String currency, String detail) {
		this.logs.save(new AuditLog(UUID.randomUUID(), Instant.now(this.clock), actor.userId(),
				truncate(actor.username(), MAX_USERNAME), actor.role(), action, entityType, entityId,
				amount == null ? null : amount.setScale(2), currency, truncate(detail, MAX_DETAIL)));
	}

	private static String truncate(String value, int max) {
		if (value == null) {
			return null;
		}
		return value.length() <= max ? value : value.substring(0, max);
	}

}
