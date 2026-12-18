package com.aastha.banking.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.audit.AuditActor;
import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;

/** Sign-in, sign-out and password changes against the {@code users} table. */
@Service
public class AuthService {

	private final UserRepository users;

	private final SessionService sessions;

	private final PasswordEncoder passwordEncoder;

	private final AuditService audit;

	private final Clock clock;

	public AuthService(UserRepository users, SessionService sessions, PasswordEncoder passwordEncoder,
			AuditService audit, Clock clock) {
		this.users = users;
		this.sessions = sessions;
		this.passwordEncoder = passwordEncoder;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public LoginResult login(String rawUsername, String rawPassword) {
		String username = normalizeUsername(rawUsername);
		AppUser user = username.isBlank() ? null : this.users.findByUsername(username).orElse(null);
		boolean valid = user != null && user.isEnabled() && rawPassword != null
				&& this.passwordEncoder.matches(rawPassword, user.getPasswordHash());
		if (!valid) {
			AuditActor actor = new AuditActor(null, username.isBlank() ? "(blank)" : username, null);
			this.audit.recordAs(actor, "LOGIN_FAILED", "USER", user == null ? null : user.getId(), null, null,
					"Invalid username or password");
			throw ApiException.unauthorized("INVALID_CREDENTIALS", "Wrong username or password.");
		}
		SessionService.IssuedSession session = this.sessions.create(user);
		AuditActor actor = new AuditActor(user.getId(), user.getUsername(), user.getRole().name());
		this.audit.recordAs(actor, "LOGIN_SUCCEEDED", "USER", user.getId(), null, null, "Signed in");
		return new LoginResult(AuthenticatedUser.from(user), session);
	}

	@Transactional
	public Optional<AuthenticatedUser> logout(String token) {
		Optional<AuthenticatedUser> user = this.sessions.revoke(token);
		user.ifPresent((signedIn) -> this.audit.recordAs(
				new AuditActor(signedIn.id(), signedIn.username(), signedIn.role().name()), "LOGOUT", "USER",
				signedIn.id(), null, null, "Signed out"));
		return user;
	}

	@Transactional
	public void changePassword(AuthenticatedUser actor, String currentPassword, String newPassword) {
		AppUser user = this.users.findById(actor.id())
			.orElseThrow(() -> ApiException.unauthorized("UNAUTHENTICATED", "Sign in to continue."));
		if (currentPassword == null || !this.passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
			throw ApiException.badRequest("INVALID_CURRENT_PASSWORD", "Current password is incorrect.");
		}
		if (newPassword == null || newPassword.length() < 8) {
			throw ApiException.badRequest("WEAK_PASSWORD", "New password must be at least 8 characters.");
		}
		if (this.passwordEncoder.matches(newPassword, user.getPasswordHash())) {
			throw ApiException.badRequest("PASSWORD_REUSED", "New password must differ from the current password.");
		}
		user.changePasswordHash(this.passwordEncoder.encode(newPassword), Instant.now(this.clock));
		this.sessions.revokeAllForUser(user.getId());
		this.audit.record("PASSWORD_CHANGED", "USER", user.getId(), null, null,
				"Changed own password; all sessions were signed out");
	}

	public static String normalizeUsername(String username) {
		return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
	}

	public record LoginResult(AuthenticatedUser user, SessionService.IssuedSession session) {
	}

}
