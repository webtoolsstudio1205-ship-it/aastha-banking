package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A reserve against an account's ledger balance; holds never post to the ledger. */
@Entity
@Table(name = "account_holds")
public class AccountHold {

	@Id
	private UUID id;

	@Column(name = "account_id", nullable = false)
	private UUID accountId;

	@Column(nullable = false)
	private BigDecimal amount;

	@Column(nullable = false, length = 200)
	private String reason;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private HoldStatus status;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "released_at")
	private Instant releasedAt;

	protected AccountHold() {
	}

	public AccountHold(UUID id, UUID accountId, BigDecimal amount, String reason, HoldStatus status, Instant createdAt,
			Instant releasedAt) {
		this.id = id;
		this.accountId = accountId;
		this.amount = amount;
		this.reason = reason;
		this.status = status;
		this.createdAt = createdAt;
		this.releasedAt = releasedAt;
	}

	public void release(Instant when) {
		this.status = HoldStatus.RELEASED;
		this.releasedAt = when;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getAccountId() {
		return this.accountId;
	}

	public BigDecimal getAmount() {
		return this.amount;
	}

	public String getReason() {
		return this.reason;
	}

	public HoldStatus getStatus() {
		return this.status;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public Instant getReleasedAt() {
		return this.releasedAt;
	}

}
