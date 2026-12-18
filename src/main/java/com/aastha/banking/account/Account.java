package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.aastha.banking.customer.Customer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "accounts")
public class Account {

	@Id
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "customer_id", nullable = false)
	private Customer customer;

	@Column(name = "account_number", nullable = false, unique = true, length = 24)
	private String accountNumber;

	/** General-ledger sub-account that holds this customer's balance. */
	@Column(name = "gl_code", nullable = false, unique = true, length = 24)
	private String glCode;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private AccountType type;

	@Column(nullable = false, length = 3)
	private String currency;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private AccountStatus status;

	@Column(name = "opened_at", nullable = false)
	private Instant openedAt;

	/** Annual interest rate in percent, e.g. 4.0000 means 4% per year. Savings only. */
	@Column(name = "interest_rate", nullable = false, precision = 7, scale = 4)
	private BigDecimal interestRate;

	protected Account() {
	}

	public Account(UUID id, Customer customer, String accountNumber, String glCode, AccountType type, String currency,
			AccountStatus status, Instant openedAt) {
		this.id = id;
		this.customer = customer;
		this.accountNumber = accountNumber;
		this.glCode = glCode;
		this.type = type;
		this.currency = currency;
		this.status = status;
		this.openedAt = openedAt;
		this.interestRate = new BigDecimal("0.0000");
	}

	public UUID getId() {
		return this.id;
	}

	public Customer getCustomer() {
		return this.customer;
	}

	public String getAccountNumber() {
		return this.accountNumber;
	}

	public String getGlCode() {
		return this.glCode;
	}

	public AccountType getType() {
		return this.type;
	}

	public String getCurrency() {
		return this.currency;
	}

	public AccountStatus getStatus() {
		return this.status;
	}

	public Instant getOpenedAt() {
		return this.openedAt;
	}

	public boolean isActive() {
		return this.status == AccountStatus.ACTIVE;
	}

	public BigDecimal getInterestRate() {
		return this.interestRate;
	}

	public void changeStatus(AccountStatus status) {
		this.status = status;
	}

	public void changeInterestRate(BigDecimal annualRatePercent) {
		this.interestRate = annualRatePercent;
	}

}
