package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TransferResult(UUID entryId, String reference, String status, UUID fromAccountId, UUID toAccountId,
		BigDecimal amount, String currency, BigDecimal fromBalance, BigDecimal toBalance, boolean replayed,
		Instant postedAt) {
}
