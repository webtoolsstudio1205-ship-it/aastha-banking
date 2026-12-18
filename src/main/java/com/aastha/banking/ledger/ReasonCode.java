package com.aastha.banking.ledger;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

import com.aastha.banking.common.ApiException;

/** Reason codes required on every reversal and manual adjustment. */
public enum ReasonCode {

	DUPLICATE_POSTING,
	WRONG_AMOUNT,
	WRONG_ACCOUNT,
	CUSTOMER_REQUEST,
	SYSTEM_ERROR,
	FRAUD_SUSPECTED,
	OTHER;

	public static ReasonCode parse(String raw) {
		if (raw == null || raw.isBlank()) {
			throw ApiException.badRequest("REASON_CODE_REQUIRED", "reasonCode is required");
		}
		String normalized = raw.trim().toUpperCase(Locale.ROOT);
		try {
			return valueOf(normalized);
		}
		catch (IllegalArgumentException ex) {
			String allowed = Arrays.stream(values()).map(Enum::name).collect(Collectors.joining(", "));
			throw ApiException.badRequest("INVALID_REASON_CODE",
					"reasonCode must be one of: " + allowed);
		}
	}

}
