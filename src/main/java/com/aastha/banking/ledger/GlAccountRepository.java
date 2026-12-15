package com.aastha.banking.ledger;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GlAccountRepository extends JpaRepository<GlAccount, String> {

	List<GlAccount> findAllByOrderByCodeAsc();

}
