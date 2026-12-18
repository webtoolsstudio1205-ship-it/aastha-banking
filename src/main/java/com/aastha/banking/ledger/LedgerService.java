package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.account.Account;
import com.aastha.banking.account.AccountHoldRepository;
import com.aastha.banking.account.AccountRepository;
import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;
import com.aastha.banking.common.GlCodes;

/** Posts balanced double-entry journal entries. */
@Service
public class LedgerService {

	private final JournalEntryRepository entries;

	private final AccountRepository accounts;

	private final AccountHoldRepository holds;

	private final JdbcTemplate jdbc;

	private final AuditService audit;

	private final Clock clock;

	public LedgerService(JournalEntryRepository entries, AccountRepository accounts, AccountHoldRepository holds,
			JdbcTemplate jdbc, AuditService audit, Clock clock) {
		this.entries = entries;
		this.accounts = accounts;
		this.holds = holds;
		this.jdbc = jdbc;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public Posting deposit(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		requireActive(account);
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.DEPOSIT, "DEP", description,
				GlCodes.CASH, account.getGlCode(), amount, null);
		this.audit.record("DEPOSIT", "JOURNAL_ENTRY", entry.getId(), amount, account.getCurrency(),
				"Deposit to account " + account.getAccountNumber() + describe(description));
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		return toPosting(entry, account, amount, balance);
	}

	@Transactional
	public Posting withdraw(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		requireActive(account);
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		BigDecimal available = availableBalance(account);
		if (available.compareTo(amount) < 0) {
			throw ApiException.conflict("INSUFFICIENT_FUNDS",
					"Account " + account.getAccountNumber() + " has " + available + " available, requested " + amount);
		}
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.WITHDRAWAL, "WDR", description,
				account.getGlCode(), GlCodes.CASH, amount, null);
		this.audit.record("WITHDRAWAL", "JOURNAL_ENTRY", entry.getId(), amount, account.getCurrency(),
				"Withdrawal from account " + account.getAccountNumber() + describe(description));
		return toPosting(entry, account, amount, balance.subtract(amount));
	}

	/**
	 * Mirrors an existing journal entry line for line. The original entry is never
	 * edited, and an entry can be reversed at most once.
	 *
	 * <p>Reversals are deliberately not blocked by the account's current balance:
	 * unwinding an erroneous deposit must still work after the funds were spent.
	 */
	@Transactional
	public JournalEntryView reverse(UUID entryId, String reasonCodeValue, String description) {
		ReasonCode reason = ReasonCode.parse(reasonCodeValue);

		// Lock the original entry row so two concurrent reversals serialize.
		List<UUID> locked = this.jdbc.query("select id from journal_entries where id = ? for update",
				(rs, rowNum) -> rs.getObject("id", UUID.class), entryId);
		if (locked.isEmpty()) {
			throw ApiException.notFound("Journal entry " + entryId + " not found");
		}
		JournalEntry original = this.entries.findWithLinesById(entryId)
			.orElseThrow(() -> ApiException.notFound("Journal entry " + entryId + " not found"));
		if (original.getKind() == JournalKind.REVERSAL) {
			throw ApiException.conflict("CANNOT_REVERSE_REVERSAL",
					"Journal entry " + original.getReference() + " is itself a reversal");
		}
		if (this.entries.findByReversalOfEntryId(entryId).isPresent()) {
			throw ApiException.conflict("ENTRY_ALREADY_REVERSED",
					"Journal entry " + original.getReference() + " has already been reversed");
		}

		// Lock every customer account touched by the original (in id order) so a
		// reversal cannot race a freeze, closure or balance movement.
		List<UUID> affectedAccountIds = original.getLines().stream()
			.map(JournalLine::getGlCode)
			.distinct()
			.map(this.accounts::findByGlCode)
			.flatMap(Optional::stream)
			.map(Account::getId)
			.sorted()
			.toList();
		for (UUID accountId : affectedAccountIds) {
			requireActive(lockAccount(accountId));
		}

		Instant now = Instant.now(this.clock);
		String note = trimToNull(description);
		String reversalDescription = "Reversal of " + original.getReference()
				+ (note == null ? "" : ": " + note);
		JournalEntry reversal = new JournalEntry(UUID.randomUUID(), nextReference("REV"), JournalKind.REVERSAL,
				reversalDescription, now, original.getId(), reason.name());
		for (JournalLine line : original.getLines()) {
			Direction opposite = line.getDirection() == Direction.DEBIT ? Direction.CREDIT : Direction.DEBIT;
			reversal.addLine(line.getGlCode(), opposite, line.getAmount());
		}
		this.entries.saveAndFlush(reversal);

		BigDecimal amount = debitTotal(original.getLines());
		this.audit.record("REVERSAL", "JOURNAL_ENTRY", reversal.getId(), amount, currencyOf(original),
				"Reversed " + original.getReference() + " (" + reason.name() + ")" + describe(note));
		return JournalEntryView.from(reversal);
	}

	/**
	 * Posts a manual adjustment against GL 1990 Adjustment Suspense. A CREDIT
	 * increases the customer deposit liability; a DEBIT reduces it, provided the
	 * account holds enough balance.
	 */
	@Transactional
	public JournalEntryView adjust(UUID accountId, Direction direction, BigDecimal amount, String reasonCodeValue,
			String description) {
		ReasonCode reason = ReasonCode.parse(reasonCodeValue);
		if (direction == null) {
			throw ApiException.badRequest("DIRECTION_REQUIRED", "direction is required");
		}
		Account account = lockAccount(accountId);
		requireActive(account);
		BigDecimal money = amount.setScale(2);

		String debitGl;
		String creditGl;
		if (direction == Direction.CREDIT) {
			debitGl = GlCodes.ADJUSTMENT_SUSPENSE;
			creditGl = account.getGlCode();
		}
		else {
			debitGl = account.getGlCode();
			creditGl = GlCodes.ADJUSTMENT_SUSPENSE;
			BigDecimal available = availableBalance(account);
			if (available.compareTo(money) < 0) {
				throw ApiException.conflict("INSUFFICIENT_FUNDS",
						"Account " + account.getAccountNumber() + " has " + available + " available, requested "
								+ money);
			}
		}

		String note = trimToNull(description);
		String actionWord = direction.name().toLowerCase(Locale.ROOT);
		String entryDescription = note == null ? "Manual " + actionWord + " adjustment" : note;
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.ADJUSTMENT, "ADJ", entryDescription,
				debitGl, creditGl, money, reason.name());
		this.audit.record("ADJUSTMENT", "JOURNAL_ENTRY", entry.getId(), money, account.getCurrency(),
				"Manual " + actionWord + " adjustment to account " + account.getAccountNumber() + " ("
						+ reason.name() + ")" + describe(note));
		return JournalEntryView.from(entry);
	}

	/**
	 * Charges a fee against the customer's available balance: DEBIT customer
	 * deposit liability / CREDIT 4000 Fee Income.
	 */
	@Transactional
	public JournalEntryView chargeFee(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		requireActive(account);
		BigDecimal money = amount.setScale(2);
		BigDecimal available = availableBalance(account);
		if (available.compareTo(money) < 0) {
			throw ApiException.conflict("INSUFFICIENT_FUNDS",
					"Account " + account.getAccountNumber() + " has " + available + " available, requested " + money);
		}
		String note = trimToNull(description);
		String entryDescription = note == null ? "Service fee" : note;
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.FEE, "FEE", entryDescription,
				account.getGlCode(), GlCodes.FEE_INCOME, money, null);
		this.audit.record("FEE", "JOURNAL_ENTRY", entry.getId(), money, account.getCurrency(),
				"Fee charged to account " + account.getAccountNumber() + describe(note));
		return JournalEntryView.from(entry);
	}

	/**
	 * Posts a daily savings interest accrual for an account already locked by the
	 * accrual service: DEBIT 5000 Interest Expense / CREDIT customer deposit
	 * liability.
	 */
	@Transactional
	public JournalEntry postInterestAccrual(UUID accountId, BigDecimal amount, String description) {
		Account account = lockAccount(accountId);
		requireActive(account);
		BigDecimal money = amount.setScale(2);
		JournalEntry entry = post(UUID.randomUUID(), account, JournalKind.INTEREST_ACCRUAL, "INT", description,
				GlCodes.INTEREST_EXPENSE, account.getGlCode(), money, null);
		this.audit.record("INTEREST_ACCRUAL", "JOURNAL_ENTRY", entry.getId(), money, account.getCurrency(),
				description);
		return entry;
	}

	private static String describe(String description) {
		return description == null || description.isBlank() ? "" : ": " + description.trim();
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	/** Creates and persists an entry that debits {@code debitGl} and credits {@code creditGl}. */
	JournalEntry post(UUID entryId, Account account, JournalKind kind, String prefix, String description,
			String debitGl, String creditGl, BigDecimal amount, String reasonCode) {
		requireActive(account);
		Instant now = Instant.now(this.clock);
		JournalEntry entry = new JournalEntry(entryId, nextReference(prefix), kind, description, now, null,
				reasonCode);
		entry.addLine(debitGl, Direction.DEBIT, amount);
		entry.addLine(creditGl, Direction.CREDIT, amount);
		this.entries.saveAndFlush(entry);
		return entry;
	}

	Account lockAccount(UUID accountId) {
		return this.accounts.findByIdForUpdate(accountId)
			.orElseThrow(() -> ApiException.notFound("Account " + accountId + " not found"));
	}

	private static void requireActive(Account account) {
		if (!account.isActive()) {
			throw ApiException.conflict("ACCOUNT_NOT_ACTIVE",
					"Account " + account.getAccountNumber() + " is " + account.getStatus());
		}
	}

	private BigDecimal availableBalance(Account account) {
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		BigDecimal held = this.holds.activeTotal(account.getId()).setScale(2);
		return balance.subtract(held);
	}

	String nextReference(String prefix) {
		Long value = this.jdbc.queryForObject("select nextval('journal_reference_seq')", Long.class);
		return "%s-%09d".formatted(prefix, value);
	}

	private BigDecimal debitTotal(List<JournalLine> lines) {
		return lines.stream()
			.filter((line) -> line.getDirection() == Direction.DEBIT)
			.map(JournalLine::getAmount)
			.reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
	}

	private String currencyOf(JournalEntry entry) {
		List<String> currencies = this.jdbc.query("""
				select distinct a.currency
				from accounts a
				join journal_lines l on l.gl_code = a.gl_code
				where l.entry_id = ?
				""", (rs, rowNum) -> rs.getString("currency"), entry.getId());
		return currencies.isEmpty() ? "INR" : currencies.get(0);
	}

	private Posting toPosting(JournalEntry entry, Account account, BigDecimal amount, BigDecimal balance) {
		return new Posting(entry.getId(), entry.getReference(), entry.getKind().name(), account.getId(), amount,
				balance, entry.getCreatedAt());
	}

}
