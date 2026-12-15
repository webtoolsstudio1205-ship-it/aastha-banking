package com.aastha.banking.report;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

	private final TrialBalanceService trialBalanceService;

	public ReportController(TrialBalanceService trialBalanceService) {
		this.trialBalanceService = trialBalanceService;
	}

	@GetMapping("/trial-balance")
	public TrialBalanceView trialBalance() {
		return this.trialBalanceService.trialBalance();
	}

}
