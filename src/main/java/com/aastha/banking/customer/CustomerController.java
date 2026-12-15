package com.aastha.banking.customer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

	private final CustomerService customerService;

	public CustomerController(CustomerService customerService) {
		this.customerService = customerService;
	}

	@PostMapping
	public ResponseEntity<CustomerView> create(@Valid @RequestBody CreateCustomerRequest request) {
		Customer customer = this.customerService.create(request.firstName(), request.lastName(), request.email());
		return ResponseEntity.status(HttpStatus.CREATED).body(CustomerView.from(customer));
	}

	@GetMapping("/{id}")
	public CustomerView get(@PathVariable UUID id) {
		return CustomerView.from(this.customerService.get(id));
	}

	@GetMapping
	public List<CustomerView> list() {
		return this.customerService.list().stream().map(CustomerView::from).toList();
	}

	public record CreateCustomerRequest(
			@NotBlank @Size(max = 80) String firstName,
			@NotBlank @Size(max = 80) String lastName,
			@NotBlank @Email @Size(max = 255) String email) {
	}

	public record CustomerView(UUID id, String firstName, String lastName, String email, Instant createdAt) {

		static CustomerView from(Customer customer) {
			return new CustomerView(customer.getId(), customer.getFirstName(), customer.getLastName(),
					customer.getEmail(), customer.getCreatedAt());
		}
	}

}
