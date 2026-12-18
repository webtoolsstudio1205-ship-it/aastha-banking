package com.aastha.banking.ledger;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, UUID> {

	@EntityGraph(attributePaths = "lines")
	@Query("select e from JournalEntry e where e.id = :id")
	Optional<JournalEntry> findWithLinesById(@Param("id") UUID id);

	@EntityGraph(attributePaths = "lines")
	List<JournalEntry> findAllByOrderByCreatedAtDesc(Pageable pageable);

	Optional<JournalEntry> findByReversalOfEntryId(UUID reversalOfEntryId);

	List<JournalEntry> findByReversalOfEntryIdIn(Collection<UUID> reversalOfEntryIds);

}
