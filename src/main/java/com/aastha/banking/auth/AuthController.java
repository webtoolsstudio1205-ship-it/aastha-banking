package com.aastha.banking.auth;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.aastha.banking.common.ApiException;

/**
 * Cookie-session auth endpoints.
 *
 * <p>{@code status} is public so the console can decide whether to show the sign-in screen,
 * {@code login} sets an HttpOnly session cookie, {@code logout} revokes it, and the protected
 * endpoints report or change the signed-in operator.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

	private final AuthService authService;

	private final SessionService sessions;

	public AuthController(AuthService authService, SessionService sessions) {
		this.authService = authService;
		this.sessions = sessions;
	}

	@GetMapping("/status")
	public Map<String, Object> status(Authentication authentication) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("authRequired", true);
		AuthenticatedUser user = principal(authentication);
		body.put("authenticated", user != null);
		if (user != null) {
			body.put("user", userView(user));
		}
		return body;
	}

	@PostMapping("/login")
	public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody LoginRequest request,
			HttpServletRequest httpRequest) {
		AuthService.LoginResult result = this.authService.login(request.username(), request.password());
		ResponseCookie cookie = sessionCookie(result.session().token(), this.sessions.ttlSeconds(),
				isSecure(httpRequest));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("ok", true);
		body.put("user", userView(result.user()));
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.toString()).body(body);
	}

	@PostMapping("/logout")
	public ResponseEntity<Map<String, Object>> logout(HttpServletRequest httpRequest) {
		this.authService.logout(readCookie(httpRequest));
		ResponseCookie expired = sessionCookie("", 0, isSecure(httpRequest));
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, expired.toString()).body(Map.of("ok", true));
	}

	@GetMapping("/verify")
	public Map<String, Object> verify(Authentication authentication) {
		AuthenticatedUser user = principal(authentication);
		if (user == null) {
			throw ApiException.unauthorized("UNAUTHENTICATED", "Sign in to continue.");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("ok", true);
		body.put("authRequired", true);
		body.put("user", userView(user));
		return body;
	}

	@PostMapping("/change-password")
	public ResponseEntity<Map<String, Object>> changePassword(@Valid @RequestBody ChangePasswordRequest request,
			Authentication authentication, HttpServletRequest httpRequest) {
		AuthenticatedUser user = principal(authentication);
		if (user == null) {
			throw ApiException.unauthorized("UNAUTHENTICATED", "Sign in to continue.");
		}
		this.authService.changePassword(user, request.currentPassword(), request.newPassword());
		ResponseCookie expired = sessionCookie("", 0, isSecure(httpRequest));
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("ok", true);
		body.put("reauthenticate", true);
		return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, expired.toString()).body(body);
	}

	private static Map<String, Object> userView(AuthenticatedUser user) {
		Map<String, Object> view = new LinkedHashMap<>();
		view.put("id", user.id().toString());
		view.put("username", user.username());
		view.put("role", user.role().name());
		return view;
	}

	private static AuthenticatedUser principal(Authentication authentication) {
		if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
			return user;
		}
		return null;
	}

	private static String readCookie(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		for (Cookie cookie : cookies) {
			if (SessionService.COOKIE_NAME.equals(cookie.getName())) {
				return cookie.getValue();
			}
		}
		return null;
	}

	private static boolean isSecure(HttpServletRequest request) {
		return request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
	}

	private static ResponseCookie sessionCookie(String value, long maxAgeSeconds, boolean secure) {
		return ResponseCookie.from(SessionService.COOKIE_NAME, value)
			.httpOnly(true)
			.secure(secure)
			.sameSite("Lax")
			.path("/")
			.maxAge(Duration.ofSeconds(maxAgeSeconds))
			.build();
	}

	public record LoginRequest(@NotBlank @Size(max = 80) String username,
			@NotBlank @Size(max = 200) String password) {
	}

	public record ChangePasswordRequest(@NotBlank @Size(max = 200) String currentPassword,
			@NotBlank @Size(min = 8, max = 200, message = "newPassword must be at least 8 characters") String newPassword) {
	}

}
