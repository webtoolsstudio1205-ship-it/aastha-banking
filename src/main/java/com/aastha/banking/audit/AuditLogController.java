package com.aastha.banking.audit;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only audit trail. Only ADMIN and AUDITOR roles may call this (enforced in security config). */
@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditLogController {

	private final AuditLogRepository logs;

	public AuditLogController(AuditLogRepository logs) {
		this.logs = logs;
	}

	@GetMapping
	public List<AuditLogView> list(@RequestParam(defaultValue = "100") int limit) {
		int size = Math.min(Math.max(limit, 1), 500);
		return this.logs.findAllByOrderByOccurredAtDesc(PageRequest.of(0, size)).stream()
			.map(AuditLogView::from)
			.toList();
	}

}
