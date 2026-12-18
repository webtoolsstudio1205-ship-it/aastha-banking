package com.aastha.banking.audit;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AuditLogView(UUID id, Instant occurredAt, UUID actorUserId, String actorUsername, String actorRole,
		String action, String entityType, UUID entityId, BigDecimal amount, String currency, String detail) {

	static AuditLogView from(AuditLog log) {
		return new AuditLogView(log.getId(), log.getOccurredAt(), log.getActorUserId(), log.getActorUsername(),
				log.getActorRole(), log.getAction(), log.getEntityType(), log.getEntityId(), log.getAmount(),
				log.getCurrency(), log.getDetail());
	}

}
