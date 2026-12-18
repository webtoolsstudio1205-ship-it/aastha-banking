package com.aastha.banking.interest;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InterestAccrualRepository extends JpaRepository<InterestAccrual, UUID> {

	boolean existsByAccountIdAndAccrualDate(UUID accountId, LocalDate accrualDate);

}
