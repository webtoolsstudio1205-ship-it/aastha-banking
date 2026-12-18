package com.aastha.banking.account;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class HoldController {

	private final HoldService holdService;

	public HoldController(HoldService holdService) {
		this.holdService = holdService;
	}

	@GetMapping("/accounts/{accountId}/holds")
	public List<AccountHoldView> list(@PathVariable UUID accountId) {
		return this.holdService.list(accountId);
	}

	@PostMapping("/accounts/{accountId}/holds")
	public ResponseEntity<AccountHoldView> place(@PathVariable UUID accountId,
			@Valid @RequestBody PlaceHoldRequest request) {
		AccountHoldView hold = this.holdService.place(accountId, request.amount(), request.reason());
		return ResponseEntity.status(HttpStatus.CREATED).body(hold);
	}

	@PostMapping("/holds/{holdId}/release")
	public AccountHoldView release(@PathVariable UUID holdId,
			@Valid @RequestBody(required = false) ReleaseHoldRequest request) {
		return this.holdService.release(holdId, request == null ? null : request.reason());
	}

	public record PlaceHoldRequest(
			@NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
			@DecimalMax(value = "1000000000.00", message = "amount is too large")
			@Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places")
			BigDecimal amount,
			@NotBlank @Size(max = 200) String reason) {
	}

	public record ReleaseHoldRequest(@Size(max = 200) String reason) {
	}

}
