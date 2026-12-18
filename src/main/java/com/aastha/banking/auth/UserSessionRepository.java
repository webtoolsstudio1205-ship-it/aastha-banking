package com.aastha.banking.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

	@EntityGraph(attributePaths = "user")
	@Query("select s from UserSession s where s.tokenHash = :tokenHash")
	Optional<UserSession> findWithUserByTokenHash(@Param("tokenHash") String tokenHash);

	void deleteByUserId(UUID userId);

	void deleteByExpiresAtBefore(Instant cutoff);

}
