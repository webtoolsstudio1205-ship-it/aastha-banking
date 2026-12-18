package com.aastha.banking.interest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AccrualRunResult(LocalDate accrualDate, int accountsEvaluated, int accountsAccrued,
		int accountsSkipped, BigDecimal totalAccrued, List<InterestAccrualView> accruals) {
}
