package com.aastha.banking.interest;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record InterestAccrualView(UUID id, UUID accountId, String accountNumber, LocalDate accrualDate,
		BigDecimal annualRate, BigDecimal balanceBasis, BigDecimal amount, UUID entryId, String entryReference,
		Instant createdAt) {
}
