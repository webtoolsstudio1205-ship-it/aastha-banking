package com.aastha.banking;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the cookie-session sign-in flow: public surface, anonymous rejection with
 * problem JSON, login cookie attributes, session-backed access and logout revocation.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityIntegrationTests {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};

	@Value("${local.server.port}")
	private int port;

	private RestClient client;

	@BeforeEach
	void setUp() {
		this.client = RestClient.builder()
			.baseUrl("http://localhost:" + this.port)
			.defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
			})
			.build();
	}

	@Test
	void healthIsPublicAndReadableFromTheDesktopShell() {
		ResponseEntity<String> response = this.client.get()
			.uri("/api/v1/health")
			.header("Origin", "http://tauri.localhost")
			.retrieve()
			.toEntity(String.class);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).contains("\"status\":\"ok\"");
		assertThat(response.getHeaders().getAccessControlAllowOrigin()).isEqualTo("*");
	}

	@Test
	void authStatusIsPublicAndReportsAnonymousState() {
		ResponseEntity<Map<String, Object>> response = this.client.get()
			.uri("/api/v1/auth/status")
			.retrieve()
			.toEntity(JSON);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsEntry("authRequired", true);
		assertThat(response.getBody()).containsEntry("authenticated", false);
		assertThat(response.getBody()).doesNotContainKey("user");
	}

	@Test
	void consoleStaysPublic() {
		ResponseEntity<String> response = this.client.get().uri("/").retrieve().toEntity(String.class);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).contains("Aastha");
	}

	@Test
	void ledgerApiRejectsAnonymousCallsWithProblemJsonAndNoBrowserChallenge() {
		ResponseEntity<String> response = this.client.get()
			.uri("/api/v1/customers")
			.retrieve()
			.toEntity(String.class);

		assertThat(response.getStatusCode().value()).isEqualTo(401);
		assertThat(response.getHeaders().getContentType().toString()).startsWith("application/problem+json");
		assertThat(response.getHeaders().getFirst("WWW-Authenticate")).isNull();
		assertThat(response.getBody()).contains("\"code\":\"UNAUTHENTICATED\"");
	}

	@Test
	void wrongPasswordIsRejectedWithInvalidCredentials() {
		ResponseEntity<Map<String, Object>> response = login("admin", "wrong");

		assertThat(response.getStatusCode().value()).isEqualTo(401);
		assertThat(response.getBody()).containsEntry("code", "INVALID_CREDENTIALS");
		assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).isNull();
	}

	@Test
	void loginSetsHttpOnlyCookieAndCookieGrantsAccessUntilLogout() {
		ResponseEntity<Map<String, Object>> response = login("admin", "admin");

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsEntry("ok", true);
		@SuppressWarnings("unchecked")
		Map<String, Object> user = (Map<String, Object>) response.getBody().get("user");
		assertThat(user).containsEntry("username", "admin").containsEntry("role", "ADMIN");
		assertThat(user).doesNotContainKeys("passwordHash", "password");

		String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(setCookie).isNotNull();
		assertThat(setCookie).contains("AASHA_SESSION=");
		assertThat(setCookie).contains("HttpOnly");
		assertThat(setCookie).contains("SameSite=Lax");
		assertThat(setCookie).contains("Path=/");
		String cookie = cookiePair(setCookie);

		ResponseEntity<Map<String, Object>> status = this.client.get()
			.uri("/api/v1/auth/status")
			.header(HttpHeaders.COOKIE, cookie)
			.retrieve()
			.toEntity(JSON);
		assertThat(status.getBody()).containsEntry("authenticated", true);
		@SuppressWarnings("unchecked")
		Map<String, Object> statusUser = (Map<String, Object>) status.getBody().get("user");
		assertThat(statusUser).containsEntry("username", "admin").containsEntry("role", "ADMIN");

		ResponseEntity<Map<String, Object>> created = this.client.post()
			.uri("/api/v1/customers")
			.header(HttpHeaders.COOKIE, cookie)
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("firstName", "Asha", "lastName", "Rao",
					"email", "asha." + UUID.randomUUID() + "@example.com"))
			.retrieve()
			.toEntity(JSON);
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getBody()).containsKey("id");

		ResponseEntity<Map<String, Object>> logout = this.client.post()
			.uri("/api/v1/auth/logout")
			.header(HttpHeaders.COOKIE, cookie)
			.retrieve()
			.toEntity(JSON);
		assertThat(logout.getStatusCode().value()).isEqualTo(200);
		assertThat(logout.getHeaders().getFirst(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");

		ResponseEntity<Map<String, Object>> afterLogout = this.client.get()
			.uri("/api/v1/customers")
			.header(HttpHeaders.COOKIE, cookie)
			.retrieve()
			.toEntity(JSON);
		assertThat(afterLogout.getStatusCode().value()).isEqualTo(401);
		assertThat(afterLogout.getBody()).containsEntry("code", "UNAUTHENTICATED");
	}

	@Test
	void unknownSessionCookieIsRejected() {
		ResponseEntity<Map<String, Object>> response = this.client.get()
			.uri("/api/v1/auth/verify")
			.header(HttpHeaders.COOKIE, "AASHA_SESSION=not-a-real-token")
			.retrieve()
			.toEntity(JSON);

		assertThat(response.getStatusCode().value()).isEqualTo(401);
	}

	private ResponseEntity<Map<String, Object>> login(String username, String password) {
		return this.client.post()
			.uri("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("username", username, "password", password))
			.retrieve()
			.toEntity(JSON);
	}

	private static String cookiePair(String setCookie) {
		return setCookie.split(";", 2)[0];
	}

}
