package com.aastha.banking.account;

/** State of a reserve on an account: ACTIVE reduces available balance, RELEASED does not. */
public enum HoldStatus {
	ACTIVE, RELEASED
}
