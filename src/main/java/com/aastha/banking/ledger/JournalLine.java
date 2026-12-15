package com.aastha.banking.ledger;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "journal_lines")
public class JournalLine {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "entry_id", nullable = false)
	private JournalEntry entry;

	@Column(name = "gl_code", nullable = false, length = 24)
	private String glCode;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 8)
	private Direction direction;

	@Column(nullable = false, precision = 19, scale = 2)
	private BigDecimal amount;

	protected JournalLine() {
	}

	JournalLine(JournalEntry entry, String glCode, Direction direction, BigDecimal amount) {
		this.entry = entry;
		this.glCode = glCode;
		this.direction = direction;
		this.amount = amount;
	}

	public Long getId() {
		return this.id;
	}

	public JournalEntry getEntry() {
		return this.entry;
	}

	public String getGlCode() {
		return this.glCode;
	}

	public Direction getDirection() {
		return this.direction;
	}

	public BigDecimal getAmount() {
		return this.amount;
	}

}
