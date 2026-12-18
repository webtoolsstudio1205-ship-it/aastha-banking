package com.aastha.banking.account;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface AccountHoldRepository extends JpaRepository<AccountHold, UUID> {

	List<AccountHold> findByAccountIdOrderByCreatedAtDesc(UUID accountId);

	long countByAccountIdAndStatus(UUID accountId, HoldStatus status);

	/** Sum of ACTIVE hold amounts; callers normally lock the account row first. */
	@Query(value = """
			select coalesce(sum(amount), 0)
			from account_holds
			where account_id = :accountId and status = 'ACTIVE'
			""", nativeQuery = true)
	BigDecimal activeTotal(@Param("accountId") UUID accountId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select h from AccountHold h where h.id = :id")
	Optional<AccountHold> findByIdForUpdate(@Param("id") UUID id);

}
