package com.aastha.banking.auth;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only operator management (enforced in security config). */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

	private final UserService userService;

	public UserController(UserService userService) {
		this.userService = userService;
	}

	@GetMapping
	public List<UserView> list() {
		return this.userService.list();
	}

	@GetMapping("/{id}")
	public UserView get(@PathVariable UUID id) {
		return this.userService.get(id);
	}

	@PostMapping
	public ResponseEntity<UserView> create(@Valid @RequestBody CreateUserRequest request) {
		UserView created = this.userService.create(request.username(), request.password(), request.role());
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@PatchMapping("/{id}")
	public UserView update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request,
			Authentication authentication) {
		AuthenticatedUser actor = authentication != null
				&& authentication.getPrincipal() instanceof AuthenticatedUser user ? user : null;
		return this.userService.update(id, request.role(), request.enabled(), request.password(), actor);
	}

	public record CreateUserRequest(
			@NotBlank @Size(max = 80)
			@Pattern(regexp = "^[A-Za-z0-9._-]{3,40}$",
					message = "username must be 3-40 characters of letters, digits, '.', '_' or '-'")
			String username,
			@NotBlank @Size(min = 8, max = 200, message = "password must be at least 8 characters")
			String password,
			@NotNull UserRole role) {
	}

	public record UpdateUserRequest(
			UserRole role,
			Boolean enabled,
			@Size(min = 8, max = 200, message = "password must be at least 8 characters")
			String password) {
	}

}
