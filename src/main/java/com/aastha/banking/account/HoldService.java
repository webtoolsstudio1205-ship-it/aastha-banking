package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;

/**
 * Places and releases reserves against an account's ledger balance. A hold does
 * not post a journal entry; it reduces the available balance used by debits.
 * Account rows are locked first, so holds serialize with withdrawals, transfers,
 * adjustments and status transitions.
 */
@Service
public class HoldService {

	private final AccountHoldRepository holds;

	private final AccountRepository accounts;

	private final AuditService audit;

	private final Clock clock;

	public HoldService(AccountHoldRepository holds, AccountRepository accounts, AuditService audit, Clock clock) {
		this.holds = holds;
		this.accounts = accounts;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<AccountHoldView> list(UUID accountId) {
		Account account = this.accounts.findById(accountId)
			.orElseThrow(() -> ApiException.notFound("Account " + accountId + " not found"));
		return this.holds.findByAccountIdOrderByCreatedAtDesc(accountId)
			.stream()
			.map((hold) -> AccountHoldView.from(hold, account.getAccountNumber()))
			.toList();
	}

	@Transactional
	public AccountHoldView place(UUID accountId, BigDecimal amount, String reason) {
		String cleanReason = requireReason(reason);
		BigDecimal money = amount.setScale(2);
		Account account = this.accounts.findByIdForUpdate(accountId)
			.orElseThrow(() -> ApiException.notFound("Account " + accountId + " not found"));
		if (!account.isActive()) {
			throw ApiException.conflict("ACCOUNT_NOT_ACTIVE",
					"Account " + account.getAccountNumber() + " is " + account.getStatus());
		}
		BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
		BigDecimal held = this.holds.activeTotal(accountId).setScale(2);
		BigDecimal available = balance.subtract(held);
		if (available.compareTo(money) < 0) {
			throw ApiException.conflict("INSUFFICIENT_FUNDS",
					"Account " + account.getAccountNumber() + " has " + available + " available (" + held
							+ " held), requested " + money);
		}

		Instant now = Instant.now(this.clock);
		AccountHold hold = this.holds.saveAndFlush(new AccountHold(UUID.randomUUID(), accountId, money, cleanReason,
				HoldStatus.ACTIVE, now, null));
		this.audit.record("HOLD_PLACED", "ACCOUNT_HOLD", hold.getId(), money, account.getCurrency(),
				"Placed hold on account " + account.getAccountNumber() + ": " + cleanReason);
		return AccountHoldView.from(hold, account.getAccountNumber());
	}

	@Transactional
	public AccountHoldView release(UUID holdId, String reason) {
		AccountHold initial = this.holds.findById(holdId)
			.orElseThrow(() -> ApiException.notFound("Hold " + holdId + " not found"));
		Account account = this.accounts.findByIdForUpdate(initial.getAccountId())
			.orElseThrow(() -> ApiException.notFound("Account " + initial.getAccountId() + " not found"));
		AccountHold hold = this.holds.findByIdForUpdate(holdId)
			.orElseThrow(() -> ApiException.notFound("Hold " + holdId + " not found"));
		if (hold.getStatus() == HoldStatus.RELEASED) {
			throw ApiException.conflict("HOLD_ALREADY_RELEASED", "Hold " + holdId + " was already released");
		}

		hold.release(Instant.now(this.clock));
		this.holds.saveAndFlush(hold);
		String note = trimToNull(reason);
		this.audit.record("HOLD_RELEASED", "ACCOUNT_HOLD", hold.getId(), hold.getAmount(), account.getCurrency(),
				"Released hold on account " + account.getAccountNumber() + (note == null ? "" : ": " + note));
		return AccountHoldView.from(hold, account.getAccountNumber());
	}

	private static String requireReason(String value) {
		String reason = trimToNull(value);
		if (reason == null) {
			throw ApiException.badRequest("REASON_REQUIRED", "reason is required");
		}
		if (reason.length() > 200) {
			throw ApiException.badRequest("REASON_TOO_LONG", "reason must be at most 200 characters");
		}
		return reason;
	}

	private static String trimToNull(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

}
