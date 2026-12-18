package com.aastha.banking.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Opaque cookie sessions backed by the {@code user_sessions} table.
 *
 * <p>The browser only holds a random token; the database stores its SHA-256 hash, so a
 * leaked database row cannot be replayed as a cookie. Sessions expire after
 * {@code app.security.session-ttl-hours} and are deleted on logout.
 */
@Service
public class SessionService {

	public static final String COOKIE_NAME = "AASHA_SESSION";

	private final UserSessionRepository sessions;

	private final Clock clock;

	private final long ttlHours;

	private final SecureRandom random = new SecureRandom();

	public SessionService(UserSessionRepository sessions, Clock clock,
			@Value("${app.security.session-ttl-hours:12}") long ttlHours) {
		if (ttlHours < 1 || ttlHours > 24 * 30) {
			throw new IllegalArgumentException("app.security.session-ttl-hours must be between 1 and 720");
		}
		this.sessions = sessions;
		this.clock = clock;
		this.ttlHours = ttlHours;
	}

	@Transactional
	public IssuedSession create(AppUser user) {
		Instant now = Instant.now(this.clock);
		this.sessions.deleteByExpiresAtBefore(now);
		byte[] bytes = new byte[32];
		this.random.nextBytes(bytes);
		String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		Instant expiresAt = now.plus(Duration.ofHours(this.ttlHours));
		this.sessions.save(new UserSession(UUID.randomUUID(), user, hashToken(token), now, expiresAt));
		return new IssuedSession(token, expiresAt);
	}

	@Transactional(readOnly = true)
	public Optional<AuthenticatedUser> resolve(String token) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		Instant now = Instant.now(this.clock);
		return this.sessions.findWithUserByTokenHash(hashToken(token))
			.filter((session) -> session.getExpiresAt().isAfter(now))
			.map(UserSession::getUser)
			.filter(AppUser::isEnabled)
			.map(AuthenticatedUser::from);
	}

	@Transactional
	public Optional<AuthenticatedUser> revoke(String token) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		return this.sessions.findWithUserByTokenHash(hashToken(token)).map((session) -> {
			AuthenticatedUser user = AuthenticatedUser.from(session.getUser());
			this.sessions.delete(session);
			return user;
		});
	}

	@Transactional
	public void revokeAllForUser(UUID userId) {
		this.sessions.deleteByUserId(userId);
	}

	public long ttlSeconds() {
		return Duration.ofHours(this.ttlHours).toSeconds();
	}

	static String hashToken(String token) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 not available", ex);
		}
	}

	public record IssuedSession(String token, Instant expiresAt) {
	}

}
