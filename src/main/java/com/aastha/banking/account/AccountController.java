package com.aastha.banking.account;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

	private static final String DEFAULT_CURRENCY = "INR";

	private final AccountService accountService;

	public AccountController(AccountService accountService) {
		this.accountService = accountService;
	}

	@PostMapping
	public ResponseEntity<AccountView> open(@Valid @RequestBody OpenAccountRequest request) {
		String currency = request.currency() == null ? DEFAULT_CURRENCY : request.currency();
		AccountView account = this.accountService.open(request.customerId(), request.type(), currency);
		return ResponseEntity.status(HttpStatus.CREATED).body(account);
	}

	@GetMapping("/{id}")
	public AccountView get(@PathVariable UUID id) {
		return this.accountService.get(id);
	}

	@GetMapping
	public List<AccountView> list(@RequestParam(required = false) UUID customerId) {
		return customerId == null ? this.accountService.list() : this.accountService.byCustomer(customerId);
	}

	@GetMapping("/{id}/statement")
	public StatementView statement(@PathVariable UUID id) {
		return this.accountService.statement(id);
	}

	@PostMapping("/{id}/freeze")
	public AccountView freeze(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
		return this.accountService.freeze(id, request.reason());
	}

	@PostMapping("/{id}/unfreeze")
	public AccountView unfreeze(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
		return this.accountService.unfreeze(id, request.reason());
	}

	@PostMapping("/{id}/dormant")
	public AccountView markDormant(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
		return this.accountService.markDormant(id, request.reason());
	}

	@PostMapping("/{id}/reactivate")
	public AccountView reactivate(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
		return this.accountService.reactivate(id, request.reason());
	}

	@PostMapping("/{id}/close")
	public AccountView close(@PathVariable UUID id, @Valid @RequestBody StatusChangeRequest request) {
		return this.accountService.close(id, request.reason());
	}

	@PatchMapping("/{id}/interest-rate")
	public AccountView setInterestRate(@PathVariable UUID id, @Valid @RequestBody InterestRateRequest request) {
		return this.accountService.setInterestRate(id, request.annualRatePercent());
	}

	public record OpenAccountRequest(
			@NotNull UUID customerId,
			@NotNull AccountType type,
			@Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter uppercase ISO code")
			String currency) {
	}

	public record StatusChangeRequest(@NotBlank @Size(max = 200) String reason) {
	}

	public record InterestRateRequest(
			@NotNull @DecimalMin(value = "0.0000", message = "annualRatePercent must be at least 0")
			@DecimalMax(value = "100.0000", message = "annualRatePercent must be at most 100")
			@Digits(integer = 3, fraction = 4, message = "annualRatePercent supports at most 4 decimal places")
			BigDecimal annualRatePercent) {
	}

}
