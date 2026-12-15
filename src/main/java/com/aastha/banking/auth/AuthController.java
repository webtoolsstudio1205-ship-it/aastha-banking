package com.aastha.banking.auth;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets the console discover whether sign-in is required and verify saved credentials.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final boolean authRequired;

	public AuthController(@Value("${app.security.password:}") String password) {
		this.authRequired = !password.isBlank();
	}

	/** Public: tells the console whether to show the sign-in screen. */
	@GetMapping("/status")
	public Map<String, Object> status() {
		return Map.of("authRequired", this.authRequired);
	}

	/** Protected when sign-in is enabled: proves the presented credentials are valid. */
	@GetMapping("/verify")
	public Map<String, Object> verify() {
		return Map.of("ok", true, "authRequired", this.authRequired);
	}

}
