package com.aastha.banking.audit;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Append-only audit row: who did what, to which entity, and optionally the money amount. */
@Entity
@Table(name = "audit_log")
public class AuditLog {

	@Id
	private UUID id;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Column(name = "actor_user_id")
	private UUID actorUserId;

	@Column(name = "actor_username", nullable = false, length = 80)
	private String actorUsername;

	@Column(name = "actor_role", length = 20)
	private String actorRole;

	@Column(nullable = false, length = 60)
	private String action;

	@Column(name = "entity_type", nullable = false, length = 40)
	private String entityType;

	@Column(name = "entity_id")
	private UUID entityId;

	@Column(precision = 19, scale = 2)
	private BigDecimal amount;

	@Column(length = 3)
	private String currency;

	@Column(length = 500)
	private String detail;

	protected AuditLog() {
	}

	public AuditLog(UUID id, Instant occurredAt, UUID actorUserId, String actorUsername, String actorRole,
			String action, String entityType, UUID entityId, BigDecimal amount, String currency, String detail) {
		this.id = id;
		this.occurredAt = occurredAt;
		this.actorUserId = actorUserId;
		this.actorUsername = actorUsername;
		this.actorRole = actorRole;
		this.action = action;
		this.entityType = entityType;
		this.entityId = entityId;
		this.amount = amount;
		this.currency = currency;
		this.detail = detail;
	}

	public UUID getId() {
		return this.id;
	}

	public Instant getOccurredAt() {
		return this.occurredAt;
	}

	public UUID getActorUserId() {
		return this.actorUserId;
	}

	public String getActorUsername() {
		return this.actorUsername;
	}

	public String getActorRole() {
		return this.actorRole;
	}

	public String getAction() {
		return this.action;
	}

	public String getEntityType() {
		return this.entityType;
	}

	public UUID getEntityId() {
		return this.entityId;
	}

	public BigDecimal getAmount() {
		return this.amount;
	}

	public String getCurrency() {
		return this.currency;
	}

	public String getDetail() {
		return this.detail;
	}

}
