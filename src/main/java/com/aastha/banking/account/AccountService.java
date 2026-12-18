package com.aastha.banking.account;

import java.math.BigDecimal;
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

	private final JdbcTemplate jdbc;

	private final AuditService audit;

	private final Clock clock;

	public AccountService(AccountRepository accounts, CustomerRepository customers, GlAccountRepository glAccounts,
			JdbcTemplate jdbc, AuditService audit, Clock clock) {
		this.accounts = accounts;
		this.customers = customers;
		this.glAccounts = glAccounts;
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
		return AccountView.of(account, BigDecimal.ZERO.setScale(2));
	}

	@Transactional(readOnly = true)
	public AccountView get(UUID id) {
		Account account = this.accounts.findById(id)
				.orElseThrow(() -> ApiException.notFound("Account " + id + " not found"));
		return AccountView.of(account, balance(account));
	}

	/** Every account with its ledger-derived balance, for the console dashboard. */
	@Transactional(readOnly = true)
	public List<AccountView> list() {
		return this.accounts.findAll().stream().map(account -> AccountView.of(account, balance(account))).toList();
	}

	@Transactional(readOnly = true)
	public List<AccountView> byCustomer(UUID customerId) {
		if (!this.customers.existsById(customerId)) {
			throw ApiException.notFound("Customer " + customerId + " not found");
		}
		return this.accounts.findByCustomerId(customerId).stream()
				.map(account -> AccountView.of(account, balance(account))).toList();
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
		return new StatementView(AccountView.of(account, running), withBalance);
	}

	private StatementView.StatementLine mapLine(ResultSet rs) throws SQLException {
		return new StatementView.StatementLine(rs.getObject("id", UUID.class), rs.getString("reference"),
				rs.getString("kind"), rs.getString("description"), rs.getTimestamp("created_at").toInstant(),
				rs.getBigDecimal("debit"), rs.getBigDecimal("credit"), null);
	}

	private BigDecimal balance(Account account) {
		return this.accounts.balanceOf(account.getGlCode());
	}

}
