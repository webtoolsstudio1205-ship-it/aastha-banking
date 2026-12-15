package com.aastha.banking.ledger;

public record GlAccountView(String code, String name, String type, String normalBalance, String parentCode,
		boolean systemAccount) {

	public static GlAccountView from(GlAccount account) {
		return new GlAccountView(account.getCode(), account.getName(), account.getType().name(),
				account.getNormalBalance().name(), account.getParentCode(), account.isSystemAccount());
	}

}
