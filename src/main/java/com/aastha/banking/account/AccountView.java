package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountView(UUID id, String accountNumber, UUID customerId, String type, String currency, String status,
		BigDecimal balance, Instant openedAt) {

	public static AccountView of(Account account, BigDecimal balance) {
		return new AccountView(account.getId(), account.getAccountNumber(), account.getCustomer().getId(),
				account.getType().name(), account.getCurrency(), account.getStatus().name(), balance,
				account.getOpenedAt());
	}

	public static AccountView of(Account account) {
		return of(account, BigDecimal.ZERO);
	}

}
