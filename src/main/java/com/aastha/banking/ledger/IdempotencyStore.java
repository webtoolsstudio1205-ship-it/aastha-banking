package com.aastha.banking.ledger;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Stores one row per processed idempotent request.
 *
 * <p>{@code insert ... on conflict do nothing} also blocks while a competing
 * transaction with the same key is still open, so two concurrent retries can
 * never both post money.
 */
@Component
public class IdempotencyStore {

	private final JdbcTemplate jdbc;

	public IdempotencyStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** @return true if this transaction claimed the key, false if it was already used */
	public boolean claim(String key, String operation, String requestHash, UUID entryId, Instant now) {
		int inserted = this.jdbc.update("""
				insert into idempotency_keys (key, operation, request_hash, entry_id, created_at)
				values (?, ?, ?, ?, ?)
				on conflict (key) do nothing
				""", key, operation, requestHash, entryId, Timestamp.from(now));
		return inserted == 1;
	}

	public Optional<StoredKey> find(String key) {
		List<StoredKey> found = this.jdbc.query(
				"select key, request_hash, entry_id from idempotency_keys where key = ?",
				(rs, rowNum) -> new StoredKey(rs.getString("key"), rs.getString("request_hash"),
						rs.getObject("entry_id", UUID.class)),
				key);
		return found.stream().findFirst();
	}

	public record StoredKey(String key, String requestHash, UUID entryId) {
	}

}
