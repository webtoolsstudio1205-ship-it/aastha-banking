package com.aastha.banking.interest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.aastha.banking.account.Account;
import com.aastha.banking.account.AccountRepository;
import com.aastha.banking.account.AccountStatus;
import com.aastha.banking.account.AccountType;
import com.aastha.banking.common.ApiException;
import com.aastha.banking.ledger.JournalEntry;
import com.aastha.banking.ledger.LedgerService;

/**
 * Posts daily interest accruals for ACTIVE savings accounts with a positive
 * annual rate.
 *
 * <p>Daily interest = balance * annualRate / 36500, rounded HALF_UP to two
 * decimals. Each account/date pair can be accrued at most once: the row lock
 * serializes with postings and lifecycle changes, and the unique constraint on
 * (account_id, accrual_date) blocks duplicate concurrent runs.
 */
@Service
public class InterestService {

	private static final BigDecimal DAYS_PER_YEAR_HUNDRED = new BigDecimal("36500");

	private final AccountRepository accounts;

	private final InterestAccrualRepository accruals;

	private final LedgerService ledger;

	private final JdbcTemplate jdbc;

	private final Clock clock;

	private final TransactionTemplate transactions;

	public InterestService(AccountRepository accounts, InterestAccrualRepository accruals, LedgerService ledger,
			JdbcTemplate jdbc, Clock clock, PlatformTransactionManager transactionManager) {
		this.accounts = accounts;
		this.accruals = accruals;
		this.ledger = ledger;
		this.jdbc = jdbc;
		this.clock = clock;
		this.transactions = new TransactionTemplate(transactionManager);
	}

	@Transactional(readOnly = true)
	public List<InterestAccrualView> list(int limit, UUID accountId) {
		int size = Math.min(Math.max(limit, 1), 200);
		if (accountId != null && !this.accounts.existsById(accountId)) {
			throw ApiException.notFound("Account " + accountId + " not found");
		}
		String where = accountId == null ? "" : " where ia.account_id = ?\n";
		String sql = """
				select ia.id, ia.account_id, a.account_number, ia.accrual_date, ia.annual_rate,
				       ia.balance_basis, ia.amount, ia.entry_id, e.reference, ia.created_at
				from interest_accruals ia
				join accounts a on a.id = ia.account_id
				join journal_entries e on e.id = ia.entry_id
				""" + where + """
				order by ia.accrual_date desc, ia.created_at desc, ia.id
				limit ?
				""";
		Object[] args = accountId == null ? new Object[] { size } : new Object[] { accountId, size };
		return this.jdbc.query(sql, (rs, rowNum) -> mapView(rs), args);
	}

	/** Runs the daily accrual for every eligible savings account, skipping duplicates. */
	public AccrualRunResult runAccrual(LocalDate requestedDate) {
		LocalDate accrualDate = requestedDate == null ? LocalDate.now(this.clock) : requestedDate;
		LocalDate today = LocalDate.now(this.clock);
		if (accrualDate.isAfter(today)) {
			throw ApiException.badRequest("FUTURE_ACCRUAL_DATE",
					"Accrual date " + accrualDate + " is in the future; today is " + today);
		}

		List<Account> candidates = this.accounts.findByTypeAndStatusOrderByAccountNumberAsc(AccountType.SAVINGS,
				AccountStatus.ACTIVE);
		List<InterestAccrualView> posted = new ArrayList<>();
		BigDecimal total = BigDecimal.ZERO.setScale(2);
		for (Account candidate : candidates) {
			InterestAccrualView view = accrueAccount(candidate.getId(), accrualDate);
			if (view != null) {
				posted.add(view);
				total = total.add(view.amount());
			}
		}
		int evaluated = candidates.size();
		return new AccrualRunResult(accrualDate, evaluated, posted.size(), evaluated - posted.size(), total, posted);
	}

	private InterestAccrualView accrueAccount(UUID accountId, LocalDate accrualDate) {
		try {
			return this.transactions.execute((status) -> {
				Account account = this.accounts.findByIdForUpdate(accountId).orElse(null);
				if (account == null || account.getType() != AccountType.SAVINGS
						|| account.getStatus() != AccountStatus.ACTIVE) {
					return null;
				}
				BigDecimal rate = account.getInterestRate();
				if (rate == null || rate.signum() <= 0) {
					return null;
				}
				if (this.accruals.existsByAccountIdAndAccrualDate(accountId, accrualDate)) {
					return null;
				}
				BigDecimal balance = this.accounts.balanceOf(account.getGlCode());
				if (balance.signum() <= 0) {
					return null;
				}
				BigDecimal amount = balance.multiply(rate)
					.divide(DAYS_PER_YEAR_HUNDRED, 2, RoundingMode.HALF_UP);
				if (amount.signum() <= 0) {
					return null;
				}

				String description = "Daily interest accrual for " + accrualDate + " at "
						+ rate.stripTrailingZeros().toPlainString() + "% p.a.";
				Instant now = Instant.now(this.clock);
				JournalEntry entry = this.ledger.postInterestAccrual(accountId, amount, description);
				InterestAccrual accrual = this.accruals.saveAndFlush(new InterestAccrual(UUID.randomUUID(), accountId,
						accrualDate, rate.setScale(4), balance.setScale(2), amount, entry.getId(), now));
				return new InterestAccrualView(accrual.getId(), accountId, account.getAccountNumber(),
						accrualDate, rate.setScale(4), balance.setScale(2), amount, entry.getId(),
						entry.getReference(), now);
			});
		}
		catch (DataIntegrityViolationException ex) {
			// A concurrent run already accrued this account/date; the transaction
			// (journal entry and audit row included) was rolled back.
			return null;
		}
	}

	private InterestAccrualView mapView(ResultSet rs) throws SQLException {
		return new InterestAccrualView(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
				rs.getString("account_number"), rs.getObject("accrual_date", LocalDate.class),
				rs.getBigDecimal("annual_rate"), rs.getBigDecimal("balance_basis"), rs.getBigDecimal("amount"),
				rs.getObject("entry_id", UUID.class), rs.getString("reference"),
				rs.getTimestamp("created_at").toInstant());
	}

}
