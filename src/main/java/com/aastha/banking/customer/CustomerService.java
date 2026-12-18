package com.aastha.banking.customer;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aastha.banking.audit.AuditService;
import com.aastha.banking.common.ApiException;

@Service
public class CustomerService {

	private final CustomerRepository customers;

	private final AuditService audit;

	private final Clock clock;

	public CustomerService(CustomerRepository customers, AuditService audit, Clock clock) {
		this.customers = customers;
		this.audit = audit;
		this.clock = clock;
	}

	@Transactional
	public Customer create(String firstName, String lastName, String email) {
		String normalizedEmail = email.trim().toLowerCase();
		if (this.customers.existsByEmailIgnoreCase(normalizedEmail)) {
			throw ApiException.conflict("EMAIL_IN_USE", "A customer with email " + normalizedEmail + " already exists");
		}
		Customer customer = this.customers.save(new Customer(UUID.randomUUID(), firstName.trim(), lastName.trim(),
				normalizedEmail, Instant.now(this.clock)));
		this.audit.record("CUSTOMER_CREATED", "CUSTOMER", customer.getId(), null, null,
				"Created customer " + customer.getEmail());
		return customer;
	}

	@Transactional(readOnly = true)
	public Customer get(UUID id) {
		return this.customers.findById(id)
				.orElseThrow(() -> ApiException.notFound("Customer " + id + " not found"));
	}

	@Transactional(readOnly = true)
	public List<Customer> list() {
		return this.customers.findAll();
	}

}
