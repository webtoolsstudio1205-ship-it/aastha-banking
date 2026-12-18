package com.aastha.banking.account;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;
import com.aastha.banking.common.GlCodes;
import com.aastha.banking.customer.Customer;
import com.aastha.banking.customer.CustomerRepository;
import com.aastha.banking.ledger.GlAccount;
import com.aastha.banking.ledger.GlAccountRepository;
import com.aastha.banking.ledger.GlAccountType;
import com.aastha.banking.ledger.NormalBalance;

@Service
public class AccountService {

	private final AccountRepository accounts;

	private final CustomerRepository customers;

	private final GlAccountRepository glAccounts;

	private final AccountHoldRepository holds;

	private final JdbcTemplate jdbc;

	private final AuditService audit;

	private final Clock clock;

	public AccountService(AccountRepository accounts, CustomerRepository customers, GlAccountRepository glAccounts,
			AccountHoldRepository holds, JdbcTemplate jdbc, AuditService audit, Clock clock) {
		this.accounts = accounts;
		this.customers = customers;
		this.glAccounts = glAccounts;
		this.holds = holds;
		this.jdbc = jdbc;
		this.audit = audit;
		this.clock = clock;
	}

	/**
	 * Opens a customer account together with its own liability sub-account in the
	 * general ledger (parent 2000). The sub-account is where the balance lives.
	 */
	@Transactional
	public AccountView open(UUID customerId, AccountType type, String currency) {
		Customer customer = this.customers.findById(customerId)
				.orElseThrow(() -> ApiException.notFound("Customer " + customerId + " not found"));

		Long sequence = this.jdbc.queryForObject("select nextval('account_number_seq')", Long.class);
		String accountNumber = "%012d".formatted(sequence);
		Instant now = Instant.now(this.clock);
		String glCode = accountNumber;

		this.glAccounts.save(new GlAccount(glCode, "Customer Deposit " + accountNumber, GlAccountType.LIABILITY,
				NormalBalance.CREDIT, GlCodes.CUSTOMER_DEPOSITS_CONTROL, false, now));
		Account account = this.accounts.save(new Account(UUID.randomUUID(), customer, accountNumber, glCode, type,
				currency, AccountStatus.ACTIVE, now));
		this.audit.record("ACCOUNT_OPENED", "ACCOUNT", account.getId(), null, account.getCurrency(),
				"Opened " + type + " account " + accountNumber);
		return AccountView.of(account, BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2));
	}

	@Transactional(readOnly = true)
	public AccountView get(UUID id) {
		Account account = this.accounts.findById(id)
				.orElseThrow(() -> ApiException.notFound("Account " + id + " not found"));
		return toView(account);
	}

	/** Every account with its ledger-derived balance, for the console dashboard. */
	@Transactional(readOnly = true)
	public List<AccountView> list() {
		return this.accounts.findAll().stream().map(this::toView).toList();
	}

	@Transactional(readOnly = true)
	public List<AccountView> byCustomer(UUID customerId) {
		if (!this.customers.existsById(customerId)) {
			throw ApiException.notFound("Customer " + customerId + " not found");
		}
		return this.accounts.findByCustomerId(customerId).stream().map(this::toView).toList();
	}

	@Transactional
	public AccountView freeze(UUID id, String reason) {
		String cleanReason = requireReason(reason);
		Account account = lockAccount(id);
		if (account.getStatus() != AccountStatus.ACTIVE) {
			throw invalidStatus(account, "freeze");
		}
		account.changeStatus(AccountStatus.FROZEN);
		return saveTransition(account, "ACCOUNT_FROZEN",
				"Froze account " + account.getAccountNumber() + ": " + cleanReason);
	}

	@Transactional
	public AccountView unfreeze(UUID id, String reason) {
		String cleanReason = requireReason(reason);
		Account account = lockAccount(id);
		if (account.getStatus() != AccountStatus.FROZEN) {
			throw invalidStatus(account, "unfreeze");
		}
		account.changeStatus(AccountStatus.ACTIVE);
		return saveTransition(account, "ACCOUNT_UNFROZEN",
				"Unfroze account " + account.getAccountNumber() + ": " + cleanReason);
	}

	@Transactional
	public AccountView markDormant(UUID id, String reason) {
		String cleanReason = requireReason(reason);
		Account account = lockAccount(id);
		if (account.getStatus() != AccountStatus.ACTIVE) {
			throw invalidStatus(account, "mark dormant");
		}
		account.changeStatus(AccountStatus.DORMANT);
		return saveTransition(account, "ACCOUNT_MARKED_DORMANT",
				"Marked account " + account.getAccountNumber() + " dormant: " + cleanReason);
	}

	@Transactional
	public AccountView reactivate(UUID id, String reason) {
		String cleanReason = requireReason(reason);
		Account account = lockAccount(id);
		if (account.getStatus() != AccountStatus.DORMANT) {
			throw invalidStatus(account, "reactivate");
		}
		account.changeStatus(AccountStatus.ACTIVE);
		return saveTransition(account, "ACCOUNT_REACTIVATED",
				"Reactivated account " + account.getAccountNumber() + ": " + cleanReason);
	}

	/**
	 * Closing is terminal. The account row lock serializes this check with any
	 * movement trying to land on the account, and closing requires no active holds
	 * and a zero ledger balance.
	 */
	@Transactional
	public AccountView close(UUID id, String reason) {
		String cleanReason = requireReason(reason);
		Account account = lockAccount(id);
		if (account.getStatus() == AccountStatus.CLOSED) {
			throw ApiException.conflict("ACCOUNT_ALREADY_CLOSED",
					"Account " + account.getAccountNumber() + " is already closed");
		}
		if (this.holds.countByAccountIdAndStatus(account.getId(), HoldStatus.ACTIVE) > 0) {
			throw ApiException.conflict("ACTIVE_HOLDS_EXIST",
					"Release active holds on account " + account.getAccountNumber() + " before closing");
		}
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		if (balance.compareTo(BigDecimal.ZERO) != 0) {
			throw ApiException.conflict("ACCOUNT_BALANCE_NOT_ZERO",
					"Account " + account.getAccountNumber() + " has balance " + balance
							+ "; bring it to zero before closing");
		}
		account.changeStatus(AccountStatus.CLOSED);
		return saveTransition(account, "ACCOUNT_CLOSED",
				"Closed account " + account.getAccountNumber() + ": " + cleanReason);
	}

	@Transactional
	public AccountView setInterestRate(UUID id, BigDecimal annualRatePercent) {
		Account account = lockAccount(id);
		if (account.getType() != AccountType.SAVINGS) {
			throw ApiException.conflict("INTEREST_NOT_APPLICABLE",
					"Account " + account.getAccountNumber() + " is " + account.getType()
							+ "; only SAVINGS accounts earn interest");
		}
		BigDecimal previous = account.getInterestRate().setScale(4);
		BigDecimal rate = annualRatePercent.setScale(4, RoundingMode.HALF_UP);
		account.changeInterestRate(rate);
		this.accounts.saveAndFlush(account);
		this.audit.record("INTEREST_RATE_CHANGED", "ACCOUNT", account.getId(), null, account.getCurrency(),
				"Changed interest rate on account " + account.getAccountNumber() + " from "
						+ previous.toPlainString() + "% to " + rate.toPlainString() + "% p.a.");
		return toView(account);
	}

	/**
	 * Chronological statement built from the ledger itself (no stored balance
	 * column to drift out of sync).
	 */
	@Transactional(readOnly = true)
	public StatementView statement(UUID accountId) {
		Account account = this.accounts.findById(accountId)
				.orElseThrow(() -> ApiException.notFound("Account " + accountId + " not found"));

		List<StatementView.StatementLine> lines = this.jdbc.query("""
				select e.id, e.reference, e.kind, e.description, e.created_at,
				       sum(case when l.direction = 'DEBIT' then l.amount else 0 end) as debit,
				       sum(case when l.direction = 'CREDIT' then l.amount else 0 end) as credit
				from journal_entries e
				join journal_lines l on l.entry_id = e.id
				where l.gl_code = ?
				group by e.id, e.reference, e.kind, e.description, e.created_at
				order by e.created_at, e.reference
				""", (rs, rowNum) -> mapLine(rs), account.getGlCode());

		BigDecimal running = BigDecimal.ZERO.setScale(2);
		List<StatementView.StatementLine> withBalance = new java.util.ArrayList<>(lines.size());
		for (StatementView.StatementLine line : lines) {
			running = running.add(line.credit()).subtract(line.debit());
			withBalance.add(new StatementView.StatementLine(line.entryId(), line.reference(), line.kind(),
					line.description(), line.postedAt(), line.debit(), line.credit(), running));
		}
		return new StatementView(AccountView.of(account, running, heldTotal(account)), withBalance);
	}

	private StatementView.StatementLine mapLine(ResultSet rs) throws SQLException {
		return new StatementView.StatementLine(rs.getObject("id", UUID.class), rs.getString("reference"),
				rs.getString("kind"), rs.getString("description"), rs.getTimestamp("created_at").toInstant(),
				rs.getBigDecimal("debit"), rs.getBigDecimal("credit"), null);
	}

	private Account lockAccount(UUID id) {
		return this.accounts.findByIdForUpdate(id)
				.orElseThrow(() -> ApiException.notFound("Account " + id + " not found"));
	}

	private AccountView saveTransition(Account account, String action, String detail) {
		this.accounts.saveAndFlush(account);
		this.audit.record(action, "ACCOUNT", account.getId(), null, account.getCurrency(), detail);
		return toView(account);
	}

	private AccountView toView(Account account) {
		return AccountView.of(account, balance(account), heldTotal(account));
	}

	private BigDecimal balance(Account account) {
		return this.accounts.balanceOf(account.getGlCode());
	}

	private BigDecimal heldTotal(Account account) {
		return this.holds.activeTotal(account.getId()).setScale(2);
	}

	private static ApiException invalidStatus(Account account, String action) {
		return ApiException.conflict("INVALID_ACCOUNT_STATUS",
				"Cannot " + action + " account " + account.getAccountNumber() + " while it is " + account.getStatus());
	}

	private static String requireReason(String value) {
		if (value == null || value.isBlank()) {
			throw ApiException.badRequest("REASON_REQUIRED", "reason is required");
		}
		String reason = value.trim();
		if (reason.length() > 200) {
			throw ApiException.badRequest("REASON_TOO_LONG", "reason must be at most 200 characters");
		}
		return reason;
	}

}
