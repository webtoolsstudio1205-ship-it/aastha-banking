package com.aastha.banking.ledger;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

@Entity
@Table(name = "journal_entries")
public class JournalEntry {

	@Id
	private UUID id;

	@Column(nullable = false, unique = true, length = 32)
	private String reference;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private JournalKind kind;

	@Column(length = 255)
	private String description;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "reversal_of_entry_id")
	private UUID reversalOfEntryId;

	@Column(name = "reason_code", length = 40)
	private String reasonCode;

	@OneToMany(mappedBy = "entry", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id asc")
	private List<JournalLine> lines = new ArrayList<>();

	protected JournalEntry() {
	}

	public JournalEntry(UUID id, String reference, JournalKind kind, String description, Instant createdAt) {
		this(id, reference, kind, description, createdAt, null, null);
	}

	public JournalEntry(UUID id, String reference, JournalKind kind, String description, Instant createdAt,
			UUID reversalOfEntryId, String reasonCode) {
		this.id = id;
		this.reference = reference;
		this.kind = kind;
		this.description = description;
		this.createdAt = createdAt;
		this.reversalOfEntryId = reversalOfEntryId;
		this.reasonCode = reasonCode;
	}

	public void addLine(String glCode, Direction direction, BigDecimal amount) {
		this.lines.add(new JournalLine(this, glCode, direction, amount));
	}

	public UUID getId() {
		return this.id;
	}

	public String getReference() {
		return this.reference;
	}

	public JournalKind getKind() {
		return this.kind;
	}

	public String getDescription() {
		return this.description;
	}

	public Instant getCreatedAt() {
		return this.createdAt;
	}

	public UUID getReversalOfEntryId() {
		return this.reversalOfEntryId;
	}

	public String getReasonCode() {
		return this.reasonCode;
	}

	public List<JournalLine> getLines() {
		return this.lines;
	}

}
