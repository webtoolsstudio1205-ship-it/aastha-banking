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

public interface AccountRepository extends JpaRepository<Account, UUID> {

	/**
	 * Takes a row lock (SELECT ... FOR UPDATE) so concurrent money movements on the
	 * same account serialize instead of racing on the balance check.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from Account a where a.id = :id")
	Optional<Account> findByIdForUpdate(@Param("id") UUID id);

	/** Credit-normal balance of a customer account: credits minus debits. */
	@Query(value = """
			select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0)
			from journal_lines
			where gl_code = :glCode
			""", nativeQuery = true)
	BigDecimal balanceOf(@Param("glCode") String glCode);

	List<Account> findByCustomerId(UUID customerId);

	List<Account> findByTypeAndStatusOrderByAccountNumberAsc(AccountType type, AccountStatus status);

	java.util.Optional<Account> findByGlCode(String glCode);

}
