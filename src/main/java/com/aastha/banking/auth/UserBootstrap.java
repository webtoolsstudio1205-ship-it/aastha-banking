package com.aastha.banking.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.aastha.banking.audit.AuditActor;
import com.aastha.banking.audit.AuditService;

/**
 * Seeds the first ADMIN user when the {@code users} table is empty, using
 * {@code APP_USER} / {@code APP_PASSWORD} (defaults {@code admin} / {@code admin}).
 * After that, credentials live in the database only and are managed through the user API.
 */
@Component
public class UserBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(UserBootstrap.class);

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final AuditService audit;

	private final Clock clock;

	private final String seedUser;

	private final String seedPassword;

	public UserBootstrap(UserRepository users, PasswordEncoder passwordEncoder, AuditService audit, Clock clock,
			@Value("${app.security.user:admin}") String seedUser,
			@Value("${app.security.password:admin}") String seedPassword) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.audit = audit;
		this.clock = clock;
		this.seedUser = seedUser;
		this.seedPassword = seedPassword;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (this.users.count() > 0) {
			return;
		}
		String username = AuthService.normalizeUsername(this.seedUser);
		if (username.isBlank() || this.seedPassword == null || this.seedPassword.isBlank()) {
			log.warn("No operator accounts exist yet and APP_USER/APP_PASSWORD are empty; "
					+ "set them to seed the first ADMIN user");
			return;
		}
		Instant now = Instant.now(this.clock);
		AppUser admin = new AppUser(UUID.randomUUID(), username, this.passwordEncoder.encode(this.seedPassword),
				UserRole.ADMIN, now);
		this.users.save(admin);
		this.audit.recordAs(new AuditActor(admin.getId(), username, UserRole.ADMIN.name()), "USER_BOOTSTRAPPED",
				"USER", admin.getId(), null, null, "Seeded initial ADMIN user from APP_USER/APP_PASSWORD");
		log.info("Seeded initial ADMIN user '{}'", username);
	}

}
