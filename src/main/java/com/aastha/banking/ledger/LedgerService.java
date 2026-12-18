package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.account.Account;
import com.aastha.banking.account.AccountRepository;
import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;
import com.aastha.banking.common.GlCodes;

/** Posts balanced double-entry journal entries. */
@Service
public class LedgerService {

	private final JournalEntryRepository entries;

	private final AccountRepository accounts;

	private final JdbcTemplate jdbc;

	private final AuditService audit;

	private final Clock clock;

	public LedgerService(JournalEntryRepository entries, AccountRepository accounts, JdbcTemplate jdbc,
			AuditService audit, Clock clock) {
		this.entries = entries;
		this.accounts = accounts;
		this.jdbc = jdbc;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public Posting deposit(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.DEPOSIT, "DEP", description,
				GlCodes.CASH, account.getGlCode(), amount);
		this.audit.record("DEPOSIT", "JOURNAL_ENTRY", entry.getId(), amount, account.getCurrency(),
				"Deposit to account " + account.getAccountNumber() + describe(description));
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		return toPosting(entry, account, amount, balance);
	}

	@Transactional
	public Posting withdraw(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		if (balance.compareTo(amount) < 0) {
			throw ApiException.conflict("INSUFFICIENT_FUNDS",
					"Account " + account.getAccountNumber() + " has " + balance + " available, requested " + amount);
		}
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.WITHDRAWAL, "WDR", description,
				account.getGlCode(), GlCodes.CASH, amount);
		this.audit.record("WITHDRAWAL", "JOURNAL_ENTRY", entry.getId(), amount, account.getCurrency(),
				"Withdrawal from account " + account.getAccountNumber() + describe(description));
		return toPosting(entry, account, amount, balance.subtract(amount));
	}

	private static String describe(String description) {
		return description == null || description.isBlank() ? "" : ": " + description.trim();
	}

	/** Creates and persists an entry that debits {@code debitGl} and credits {@code creditGl}. */
	JournalEntry post(UUID entryId, Account account, JournalKind kind, String prefix, String description,
			String debitGl, String creditGl, BigDecimal amount) {
		if (!account.isActive()) {
			throw ApiException.conflict("ACCOUNT_NOT_ACTIVE",
					"Account " + account.getAccountNumber() + " is " + account.getStatus());
		}
		Instant now = Instant.now(this.clock);
		JournalEntry entry = new JournalEntry(entryId, nextReference(prefix), kind, description, now);
		entry.addLine(debitGl, Direction.DEBIT, amount);
		entry.addLine(creditGl, Direction.CREDIT, amount);
		this.entries.saveAndFlush(entry);
		return entry;
	}

	Account lockAccount(UUID accountId) {
		return this.accounts.findByIdForUpdate(accountId)
				.orElseThrow(() -> ApiException.notFound("Account " + accountId + " not found"));
	}

	String nextReference(String prefix) {
		Long value = this.jdbc.queryForObject("select nextval('journal_reference_seq')", Long.class);
		return "%s-%09d".formatted(prefix, value);
	}

	private Posting toPosting(JournalEntry entry, Account account, BigDecimal amount, BigDecimal balance) {
		return new Posting(entry.getId(), entry.getReference(), entry.getKind().name(), account.getId(), amount,
				balance, entry.getCreatedAt());
	}

}
