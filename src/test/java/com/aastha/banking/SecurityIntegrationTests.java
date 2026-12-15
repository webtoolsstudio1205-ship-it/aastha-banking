package com.aastha.banking;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the HTTP Basic protection that is switched on by APP_PASSWORD on hosted
 * deployments: health and the console stay public, ledger endpoints require credentials.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
		properties = { "app.security.user=operator", "app.security.password=correct-horse" })
class SecurityIntegrationTests {

	private static final String VALID = basic("operator", "correct-horse");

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
	void authStatusIsPublicAndReportsThatSignInIsRequired() {
		ResponseEntity<Map> response = this.client.get().uri("/api/v1/auth/status").retrieve().toEntity(Map.class);

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsEntry("authRequired", true);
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
	void wrongPasswordIsRejected() {
		ResponseEntity<String> response = this.client.get()
			.uri("/api/v1/customers")
			.header("Authorization", basic("operator", "wrong"))
			.retrieve()
			.toEntity(String.class);

		assertThat(response.getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void validCredentialsCanUseTheLedgerApi() {
		ResponseEntity<Map> verified = this.client.get()
			.uri("/api/v1/auth/verify")
			.header("Authorization", VALID)
			.retrieve()
			.toEntity(Map.class);
		assertThat(verified.getStatusCode().value()).isEqualTo(200);
		assertThat(verified.getBody()).containsEntry("ok", true);

		ResponseEntity<Map> created = this.client.post()
			.uri("/api/v1/customers")
			.header("Authorization", VALID)
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("firstName", "Asha", "lastName", "Rao",
					"email", "asha." + UUID.randomUUID() + "@example.com"))
			.retrieve()
			.toEntity(Map.class);
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getBody()).containsKey("id");
	}

	private static String basic(String user, String password) {
		return "Basic " + Base64.getEncoder()
			.encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
	}

}
