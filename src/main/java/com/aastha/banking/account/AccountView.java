package com.aastha.banking.account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountView(UUID id, String accountNumber, UUID customerId, String type, String currency, String status,
		BigDecimal balance, Instant openedAt, BigDecimal heldAmount, BigDecimal availableBalance) {

	public static AccountView of(Account account, BigDecimal balance, BigDecimal heldAmount) {
		BigDecimal held = heldAmount == null ? BigDecimal.ZERO.setScale(2) : heldAmount.setScale(2);
		return new AccountView(account.getId(), account.getAccountNumber(), account.getCustomer().getId(),
				account.getType().name(), account.getCurrency(), account.getStatus().name(), balance,
				account.getOpenedAt(), held, balance.subtract(held));
	}

	public static AccountView of(Account account, BigDecimal balance) {
		return of(account, balance, BigDecimal.ZERO.setScale(2));
	}

	public static AccountView of(Account account) {
		return of(account, BigDecimal.ZERO);
	}

}
