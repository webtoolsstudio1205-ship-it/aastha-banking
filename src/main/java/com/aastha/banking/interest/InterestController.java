package com.aastha.banking.interest;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/interest")
public class InterestController {

	private final InterestService interestService;

	public InterestController(InterestService interestService) {
		this.interestService = interestService;
	}

	@GetMapping("/accruals")
	public List<InterestAccrualView> list(@RequestParam(defaultValue = "100") int limit,
			@RequestParam(required = false) UUID accountId) {
		return this.interestService.list(limit, accountId);
	}

	/** Runs (or backfills) the daily accrual for a UTC date; repeated dates post nothing new. */
	@PostMapping("/accruals")
	public AccrualRunResult run(@Valid @RequestBody(required = false) AccrualRequest request) {
		return this.interestService.runAccrual(request == null ? null : request.date());
	}

	public record AccrualRequest(LocalDate date) {
	}

}
