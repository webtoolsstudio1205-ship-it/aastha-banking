package com.aastha.banking.report;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trial balance: every GL account's total debits and credits.
 *
 * <p>Because each journal entry is posted with equal debits and credits, the
 * report must always balance. A non-zero difference means the ledger is broken.
 */
@Service
public class TrialBalanceService {

	private final JdbcTemplate jdbc;

	private final Clock clock;

	public TrialBalanceService(JdbcTemplate jdbc, Clock clock) {
		this.jdbc = jdbc;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public TrialBalanceView trialBalance() {
		List<TrialBalanceView.Row> rows = this.jdbc.query("""
				select g.code, g.name, g.type, g.normal_balance,
				       coalesce(sum(case when l.direction = 'DEBIT' then l.amount else 0 end), 0) as total_debit,
				       coalesce(sum(case when l.direction = 'CREDIT' then l.amount else 0 end), 0) as total_credit
				from gl_accounts g
				left join journal_lines l on l.gl_code = g.code
				group by g.code, g.name, g.type, g.normal_balance
				order by g.code
				""", (rs, rowNum) -> mapRow(rs));

		BigDecimal totalDebit = BigDecimal.ZERO.setScale(2);
		BigDecimal totalCredit = BigDecimal.ZERO.setScale(2);
		for (TrialBalanceView.Row row : new ArrayList<>(rows)) {
			totalDebit = totalDebit.add(row.debit());
			totalCredit = totalCredit.add(row.credit());
		}
		BigDecimal difference = totalDebit.subtract(totalCredit);
		return new TrialBalanceView(Instant.now(this.clock), rows, totalDebit, totalCredit, difference,
				difference.signum() == 0);
	}

	private TrialBalanceView.Row mapRow(ResultSet rs) throws SQLException {
		String normalBalance = rs.getString("normal_balance");
		BigDecimal debit = rs.getBigDecimal("total_debit");
		BigDecimal credit = rs.getBigDecimal("total_credit");
		BigDecimal balance = "DEBIT".equals(normalBalance) ? debit.subtract(credit) : credit.subtract(debit);
		return new TrialBalanceView.Row(rs.getString("code"), rs.getString("name"), rs.getString("type"),
				normalBalance, debit, credit, balance);
	}

}
