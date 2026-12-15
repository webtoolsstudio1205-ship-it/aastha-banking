package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StatementView(AccountView account, List<StatementLine> entries) {

	public record StatementLine(UUID entryId, String reference, String kind, String description, Instant postedAt,
			BigDecimal debit, BigDecimal credit, BigDecimal balance) {
	}

}
