package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountHoldView(UUID id, UUID accountId, String accountNumber, BigDecimal amount, String status,
		String reason, Instant createdAt, Instant releasedAt) {

	public static AccountHoldView from(AccountHold hold, String accountNumber) {
		return new AccountHoldView(hold.getId(), hold.getAccountId(), accountNumber, hold.getAmount(),
				hold.getStatus().name(), hold.getReason(), hold.getCreatedAt(), hold.getReleasedAt());
	}

}
