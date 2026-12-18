package com.aastha.banking.interest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One daily interest accrual per savings account and UTC date. The unique
 * (account_id, accrual_date) constraint makes repeated or concurrent runs safe.
 */
@Entity
@Table(name = "interest_accruals")
public class InterestAccrual {

	@Id
	private UUID id;

	@Column(name = "account_id", nullable = false)
	private UUID accountId;

	@Column(name = "accrual_date", nullable = false)
	private LocalDate accrualDate;

	@Column(name = "annual_rate", nullable = false, precision = 7, scale = 4)
	private BigDecimal annualRate;

	@Column(name = "balance_basis", nullable = false, precision = 19, scale = 2)
	private BigDecimal balanceBasis;

	@Column(nullable = false, precision = 19, scale = 2)
	private BigDecimal amount;

	@Column(name = "entry_id", nullable = false)
	private UUID entryId;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected InterestAccrual() {
	}

	public InterestAccrual(UUID id, UUID accountId, LocalDate accrualDate, BigDecimal annualRate,
			BigDecimal balanceBasis, BigDecimal amount, UUID entryId, Instant createdAt) {
		this.id = id;
		this.accountId = accountId;
		this.accrualDate = accrualDate;
		this.annualRate = annualRate;
		this.balanceBasis = balanceBasis;
		this.amount = amount;
		this.entryId = entryId;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return this.id;
	}

	public UUID getAccountId() {
		return this.accountId;
	}

	public LocalDate getAccrualDate() {
		return this.accrualDate;
	}

	public BigDecimal getAnnualRate() {
		return this.annualRate;
	}

	public BigDecimal getBalanceBasis() {
		return this.balanceBasis;
	}

	public BigDecimal getAmount() {
		return this.amount;
	}

	public UUID getEntryId() {
		return this.entryId;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

}
