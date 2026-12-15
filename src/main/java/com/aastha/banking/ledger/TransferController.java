package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

	private final TransferService transferService;

	public TransferController(TransferService transferService) {
		this.transferService = transferService;
	}

	/**
	 * Returns 201 for a new transfer and 200 when the same Idempotency-Key is
	 * replayed, so clients can retry safely after a timeout.
	 */
	@PostMapping
	public ResponseEntity<TransferResult> transfer(@Valid @RequestBody TransferRequest request,
			@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
		TransferResult result = this.transferService.transfer(request.fromAccountId(), request.toAccountId(),
				request.amount(), request.description(), idempotencyKey);
		return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(result);
	}

	public record TransferRequest(
			@NotNull UUID fromAccountId,
			@NotNull UUID toAccountId,
			@NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
			@DecimalMax(value = "1000000000.00", message = "amount is too large")
			@Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places")
			BigDecimal amount,
			@Size(max = 200) String description) {
	}

}
