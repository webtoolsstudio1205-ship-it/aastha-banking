package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Posting(UUID entryId, String reference, String kind, UUID accountId, BigDecimal amount,
		BigDecimal balance, Instant postedAt) {
}
