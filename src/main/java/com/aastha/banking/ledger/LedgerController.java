package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.aastha.banking.common.ApiException;

@RestController
@RequestMapping("/api/v1")
public class LedgerController {

	private final LedgerService ledgerService;

	private final GlAccountRepository glAccounts;

	private final JournalEntryRepository entries;

	public LedgerController(LedgerService ledgerService, GlAccountRepository glAccounts,
			JournalEntryRepository entries) {
		this.ledgerService = ledgerService;
		this.glAccounts = glAccounts;
		this.entries = entries;
	}

	@GetMapping("/gl/accounts")
	public List<GlAccountView> chartOfAccounts() {
		return this.glAccounts.findAllByOrderByCodeAsc().stream().map(GlAccountView::from).toList();
	}

	@GetMapping("/journal-entries")
	public List<JournalEntryView> journal(@RequestParam(defaultValue = "50") int limit) {
		int size = Math.min(Math.max(limit, 1), 200);
		List<JournalEntry> page = this.entries.findAllByOrderByCreatedAtDesc(PageRequest.of(0, size));
		return toViews(page);
	}

	@GetMapping("/journal-entries/{id}")
	public JournalEntryView entry(@PathVariable UUID id) {
		JournalEntry entry = this.entries.findWithLinesById(id)
			.orElseThrow(() -> ApiException.notFound("Journal entry " + id + " not found"));
		return JournalEntryView.from(entry, this.entries.findByReversalOfEntryId(id).orElse(null));
	}

	@PostMapping("/journal-entries/{entryId}/reverse")
	public ResponseEntity<JournalEntryView> reverse(@PathVariable UUID entryId,
			@Valid @RequestBody ReversalRequest request) {
		JournalEntryView reversal = this.ledgerService.reverse(entryId, request.reasonCode(),
				request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(reversal);
	}

	@PostMapping("/accounts/{accountId}/deposits")
	public ResponseEntity<Posting> deposit(@PathVariable UUID accountId,
			@Valid @RequestBody MoneyMovementRequest request) {
		Posting posting = this.ledgerService.deposit(accountId, request.amount(), request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(posting);
	}

	@PostMapping("/accounts/{accountId}/withdrawals")
	public ResponseEntity<Posting> withdraw(@PathVariable UUID accountId,
			@Valid @RequestBody MoneyMovementRequest request) {
		Posting posting = this.ledgerService.withdraw(accountId, request.amount(), request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(posting);
	}

	@PostMapping("/accounts/{accountId}/adjustments")
	public ResponseEntity<JournalEntryView> adjust(@PathVariable UUID accountId,
			@Valid @RequestBody AdjustmentRequest request) {
		JournalEntryView adjustment = this.ledgerService.adjust(accountId, request.direction(), request.amount(),
				request.reasonCode(), request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(adjustment);
	}

	@PostMapping("/accounts/{accountId}/fees")
	public ResponseEntity<JournalEntryView> fee(@PathVariable UUID accountId,
			@Valid @RequestBody FeeRequest request) {
		JournalEntryView fee = this.ledgerService.chargeFee(accountId, request.amount(), request.description());
		return ResponseEntity.status(HttpStatus.CREATED).body(fee);
	}

	private List<JournalEntryView> toViews(List<JournalEntry> page) {
		Set<UUID> ids = page.stream().map(JournalEntry::getId).collect(Collectors.toSet());
		Map<UUID, JournalEntry> reversals = ids.isEmpty() ? Map.of()
				: this.entries.findByReversalOfEntryIdIn(ids).stream()
					.collect(Collectors.toMap(JournalEntry::getReversalOfEntryId, Function.identity()));
		return page.stream().map((entry) -> JournalEntryView.from(entry, reversals.get(entry.getId()))).toList();
	}

	public record MoneyMovementRequest(
			@NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
			@DecimalMax(value = "1000000000.00", message = "amount is too large")
			@Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places")
			BigDecimal amount,
			@Size(max = 200) String description) {
	}

	public record ReversalRequest(
			@NotBlank @Size(max = 40) String reasonCode,
			@Size(max = 200) String description) {
	}

	public record AdjustmentRequest(
			@NotNull Direction direction,
			@NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
			@DecimalMax(value = "1000000000.00", message = "amount is too large")
			@Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places")
			BigDecimal amount,
			@NotBlank @Size(max = 40) String reasonCode,
			@Size(max = 200) String description) {
	}

	public record FeeRequest(
			@NotNull @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
			@DecimalMax(value = "1000000000.00", message = "amount is too large")
			@Digits(integer = 17, fraction = 2, message = "amount supports at most 2 decimal places")
			BigDecimal amount,
			@Size(max = 200) String description) {
	}

}
