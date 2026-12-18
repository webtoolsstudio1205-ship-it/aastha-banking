package com.aastha.banking.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;

/** Admin-only user management: create operators, change roles, enable/disable, reset passwords. */
@Service
public class UserService {

	private final UserRepository users;

	private final UserSessionRepository sessions;

	private final PasswordEncoder passwordEncoder;

	private final AuditService audit;

	private final Clock clock;

	public UserService(UserRepository users, UserSessionRepository sessions, PasswordEncoder passwordEncoder,
			AuditService audit, Clock clock) {
		this.users = users;
		this.sessions = sessions;
		this.passwordEncoder = passwordEncoder;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<UserView> list() {
		return this.users.findAllByOrderByUsernameAsc().stream().map(UserView::from).toList();
	}

	@Transactional(readOnly = true)
	public UserView get(UUID id) {
		return UserView.from(require(id));
	}

	@Transactional
	public UserView create(String rawUsername, String rawPassword, UserRole role) {
		String username = AuthService.normalizeUsername(rawUsername);
		if (username.length() < 3 || username.length() > 40 || !username.matches("[a-z0-9._-]+")) {
			throw ApiException.badRequest("INVALID_USERNAME",
					"Username must be 3-40 characters of letters, digits, '.', '_' or '-'");
		}
		if (this.users.existsByUsername(username)) {
			throw ApiException.conflict("USERNAME_IN_USE", "Username " + username + " is already taken");
		}
		if (rawPassword == null || rawPassword.length() < 8) {
			throw ApiException.badRequest("WEAK_PASSWORD", "Password must be at least 8 characters");
		}
		AppUser user = new AppUser(UUID.randomUUID(), username, this.passwordEncoder.encode(rawPassword), role,
				Instant.now(this.clock));
		this.users.save(user);
		this.audit.record("USER_CREATED", "USER", user.getId(), null, null,
				"Created " + role + " user '" + username + "'");
		return UserView.from(user);
	}

	@Transactional
	public UserView update(UUID id, UserRole role, Boolean enabled, String rawPassword, AuthenticatedUser actor) {
		AppUser user = require(id);
		if (actor != null && actor.id().equals(user.getId())) {
			if (Boolean.FALSE.equals(enabled)) {
				throw ApiException.conflict("SELF_LOCKOUT", "You cannot disable your own account");
			}
			if (role != null && role != user.getRole()) {
				throw ApiException.conflict("SELF_LOCKOUT", "You cannot change your own role");
			}
		}
		boolean removingAdmin = user.getRole() == UserRole.ADMIN && user.isEnabled()
				&& (Boolean.FALSE.equals(enabled) || (role != null && role != UserRole.ADMIN));
		if (removingAdmin && this.users.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
			throw ApiException.conflict("LAST_ADMIN", "At least one enabled ADMIN user must remain");
		}
		Instant now = Instant.now(this.clock);
		List<String> changes = new ArrayList<>();
		if (role != null && role != user.getRole()) {
			user.changeRole(role, now);
			changes.add("role=" + role);
		}
		if (enabled != null && enabled != user.isEnabled()) {
			user.setEnabled(enabled, now);
			changes.add(enabled ? "enabled" : "disabled");
			if (!enabled) {
				this.sessions.deleteByUserId(user.getId());
			}
		}
		if (rawPassword != null && !rawPassword.isEmpty()) {
			if (rawPassword.length() < 8) {
				throw ApiException.badRequest("WEAK_PASSWORD", "Password must be at least 8 characters");
			}
			user.changePasswordHash(this.passwordEncoder.encode(rawPassword), now);
			this.sessions.deleteByUserId(user.getId());
			changes.add("password reset");
		}
		if (changes.isEmpty()) {
			return UserView.from(user);
		}
		this.audit.record("USER_UPDATED", "USER", user.getId(), null, null,
				"Updated " + user.getUsername() + ": " + String.join(", ", changes));
		return UserView.from(user);
	}

	private AppUser require(UUID id) {
		return this.users.findById(id).orElseThrow(() -> ApiException.notFound("User " + id + " not found"));
	}

}
