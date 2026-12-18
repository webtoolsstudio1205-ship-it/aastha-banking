package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.account.Account;
import com.aastha.banking.account.AccountHoldRepository;
import com.aastha.banking.account.AccountRepository;
import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;

/**
 * Moves money between two customer accounts.
 *
 * <p>Both account rows are locked (in a deterministic order, so concurrent
 * transfers cannot deadlock) before the balance is checked. The optional
 * {@code Idempotency-Key} makes retries safe: replaying the same key returns the
 * original entry instead of posting twice.
 */
@Service
public class TransferService {

	private static final String OPERATION = "TRANSFER";

	private final LedgerService ledger;

	private final AccountRepository accounts;

	private final AccountHoldRepository holds;

	private final JournalEntryRepository entries;

	private final IdempotencyStore idempotency;

	private final AuditService audit;

	private final Clock clock;

	public TransferService(LedgerService ledger, AccountRepository accounts, AccountHoldRepository holds,
			JournalEntryRepository entries, IdempotencyStore idempotency, AuditService audit, Clock clock) {
		this.ledger = ledger;
		this.accounts = accounts;
		this.holds = holds;
		this.entries = entries;
		this.idempotency = idempotency;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public TransferResult transfer(UUID fromId, UUID toId, BigDecimal amount, String description,
			String idempotencyKey) {
		if (fromId.equals(toId)) {
			throw ApiException.badRequest("SAME_ACCOUNT", "Source and destination accounts must differ");
		}
		BigDecimal money = amount.setScale(2);
		Instant now = Instant.now(this.clock);
		String key = normalizeKey(idempotencyKey, now);
		String hash = fingerprint(fromId, toId, money, description);

		// Reserve the key first. When the key already exists this returns false and the
		// original entry is replayed instead of posting a second movement.
		UUID entryId = UUID.randomUUID();
		if (!this.idempotency.claim(key, OPERATION, hash, entryId, now)) {
			return replay(key, hash);
		}

		Account from;
		Account to;
		// Lock the lower account id first so two opposite transfers (A->B and B->A)
		// cannot deadlock each other, while still keeping the right accounts.
		if (fromId.compareTo(toId) < 0) {
			from = this.ledger.lockAccount(fromId);
			to = this.ledger.lockAccount(toId);
		}
		else {
			to = this.ledger.lockAccount(toId);
			from = this.ledger.lockAccount(fromId);
		}
		requireActive(from);
		requireActive(to);
		if (!from.getCurrency().equals(to.getCurrency())) {
			throw ApiException.badRequest("CURRENCY_MISMATCH",
					"Accounts use different currencies: " + from.getCurrency() + " and " + to.getCurrency());
		}

		BigDecimal fromBalance = this.accounts.balanceOf(from.getGlCode());
		BigDecimal held = this.holds.activeTotal(from.getId()).setScale(2);
		BigDecimal fromAvailable = fromBalance.subtract(held);
		if (fromAvailable.compareTo(money) < 0) {
			throw ApiException.conflict("INSUFFICIENT_FUNDS",
					"Account " + from.getAccountNumber() + " has " + fromAvailable + " available, requested " + money);
		}

		JournalEntry entry = this.ledger.post(entryId, from, JournalKind.TRANSFER, "TRF", description,
				from.getGlCode(), to.getGlCode(), money, null);
		this.audit.record("TRANSFER", "JOURNAL_ENTRY", entry.getId(), money, from.getCurrency(),
				"Transfer " + from.getAccountNumber() + " -> " + to.getAccountNumber()
						+ (description == null || description.isBlank() ? "" : ": " + description.trim()));
		return new TransferResult(entry.getId(), entry.getReference(), "POSTED", from.getId(), to.getId(), money,
				from.getCurrency(), fromBalance.subtract(money), this.accounts.balanceOf(to.getGlCode()), false,
				entry.getCreatedAt());
	}

	private void requireActive(Account account) {
		if (!account.isActive()) {
			throw ApiException.conflict("ACCOUNT_NOT_ACTIVE",
					"Account " + account.getAccountNumber() + " is " + account.getStatus());
		}
	}

	private TransferResult replay(String key, String hash) {
		IdempotencyStore.StoredKey stored = this.idempotency.find(key)
				.orElseThrow(() -> ApiException.conflict("IDEMPOTENCY_KEY_IN_PROGRESS",
						"Request with key " + key + " is still in progress"));
		if (!stored.requestHash().equals(hash)) {
			throw ApiException.conflict("IDEMPOTENCY_KEY_REUSED",
					"Key " + key + " was already used for a different transfer");
		}
		JournalEntry entry = this.entries.findWithLinesById(stored.entryId())
				.orElseThrow(() -> ApiException.conflict("IDEMPOTENCY_KEY_IN_PROGRESS",
						"Request with key " + key + " has no journal entry"));

		JournalLine debit = entry.getLines().stream().filter(line -> line.getDirection() == Direction.DEBIT)
				.findFirst().orElseThrow();
		JournalLine credit = entry.getLines().stream().filter(line -> line.getDirection() == Direction.CREDIT)
				.findFirst().orElseThrow();
		Account from = this.accounts.findByGlCode(debit.getGlCode()).orElse(null);
		Account to = this.accounts.findByGlCode(credit.getGlCode()).orElse(null);
		return new TransferResult(entry.getId(), entry.getReference(), "POSTED",
				from == null ? null : from.getId(), to == null ? null : to.getId(), debit.getAmount(),
				from == null ? null : from.getCurrency(),
				from == null ? BigDecimal.ZERO : this.accounts.balanceOf(from.getGlCode()),
				to == null ? BigDecimal.ZERO : this.accounts.balanceOf(to.getGlCode()), true, entry.getCreatedAt());
	}

	private String normalizeKey(String key, Instant now) {
		if (key == null || key.isBlank()) {
			return "auto-" + now.toEpochMilli() + "-" + UUID.randomUUID();
		}
		if (key.length() > 80 || !key.matches("[A-Za-z0-9._:-]+")) {
			throw ApiException.badRequest("INVALID_IDEMPOTENCY_KEY",
					"Idempotency-Key must be 1-80 characters of letters, digits, '.', '_', ':' or '-'");
		}
		return key;
	}

	private String fingerprint(UUID fromId, UUID toId, BigDecimal amount, String description) {
		String canonical = fromId + "|" + toId + "|" + amount.toPlainString() + "|"
				+ (description == null ? "" : description.trim());
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 not available", ex);
		}
	}

}
