package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record JournalEntryView(UUID id, String reference, String kind, String description, Instant postedAt,
		String reasonCode, UUID reversalOfEntryId, UUID reversedByEntryId, String reversedByReference,
		List<Line> lines) {

	public record Line(String glCode, String direction, BigDecimal amount) {
	}

	public static JournalEntryView from(JournalEntry entry) {
		return from(entry, null);
	}

	public static JournalEntryView from(JournalEntry entry, JournalEntry reversal) {
		List<Line> lines = entry.getLines().stream()
				.map((line) -> new Line(line.getGlCode(), line.getDirection().name(), line.getAmount()))
				.toList();
		return new JournalEntryView(entry.getId(), entry.getReference(), entry.getKind().name(),
				entry.getDescription(), entry.getCreatedAt(), entry.getReasonCode(), entry.getReversalOfEntryId(),
				reversal == null ? null : reversal.getId(), reversal == null ? null : reversal.getReference(),
				lines);
	}

}
