package com.aastha.banking.report;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TrialBalanceView(Instant asOf, List<Row> accounts, BigDecimal totalDebit, BigDecimal totalCredit,
		BigDecimal difference, boolean balanced) {

	public record Row(String code, String name, String type, String normalBalance, BigDecimal debit,
			BigDecimal credit, BigDecimal balance) {
	}

}
