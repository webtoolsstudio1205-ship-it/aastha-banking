package com.aastha.banking.ledger;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "gl_accounts")
public class GlAccount {

	@Id
	@Column(length = 24)
	private String code;

	@Column(nullable = false, length = 120)
	private String name;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private GlAccountType type;

	@Enumerated(EnumType.STRING)
	@Column(name = "normal_balance", nullable = false, length = 8)
	private NormalBalance normalBalance;

	@Column(name = "parent_code", length = 24)
	private String parentCode;

	@Column(name = "system_account", nullable = false)
	private boolean systemAccount;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected GlAccount() {
	}

	public GlAccount(String code, String name, GlAccountType type, NormalBalance normalBalance, String parentCode,
			boolean systemAccount, Instant createdAt) {
		this.code = code;
		this.name = name;
		this.type = type;
		this.normalBalance = normalBalance;
		this.parentCode = parentCode;
		this.systemAccount = systemAccount;
		this.createdAt = createdAt;
	}

	public String getCode() {
		return this.code;
	}

	public String getName() {
		return this.name;
	}

	public GlAccountType getType() {
		return this.type;
	}

	public NormalBalance getNormalBalance() {
		return this.normalBalance;
	}

	public String getParentCode() {
		return this.parentCode;
	}

	public boolean isSystemAccount() {
		return this.systemAccount;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
