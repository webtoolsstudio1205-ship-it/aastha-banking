package com.aastha.banking;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
 * End-to-end tests over real HTTP against a real PostgreSQL instance (the same
 * embedded server the app uses locally). Each test creates its own customer and
 * accounts, so the tests do not depend on execution order.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BankingApiIntegrationTests {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};

	@Value("${local.server.port}")
	private int port;

	private RestClient client;

	private String sessionCookie;

	@BeforeEach
	void setUp() {
		RestClient anonymous = RestClient.builder()
				.baseUrl("http://localhost:" + this.port)
				.defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
				})
				.build();
		ResponseEntity<Map<String, Object>> login = anonymous.post()
				.uri("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("username", "admin", "password", "admin"))
				.retrieve()
				.toEntity(JSON);
		assertThat(login.getStatusCode().value()).isEqualTo(200);
		String setCookie = login.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(setCookie).isNotNull();
		this.sessionCookie = setCookie.split(";", 2)[0];
		this.client = RestClient.builder()
				.baseUrl("http://localhost:" + this.port)
				.defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
				})
				.build();
	}

	@Test
	void healthReportsOk() {
		ResponseEntity<Map<String, Object>> response = get("/api/v1/health");

		assertThat(response.getStatusCode().value()).isEqualTo(200);
		assertThat(response.getBody()).containsEntry("status", "ok");
	}

	@Test
	void depositAndWithdrawalUpdateTheLedgerBalance() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString(), "INR");
		String accountId = account.get("id").toString();

		assertThat(money(account, "balance")).isEqualByComparingTo("0.00");
		assertThat(account.get("accountNumber").toString()).matches("\\d{12}");

		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 500.25, "description", "cash deposit"));
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		assertThat(money(deposit.getBody(), "balance")).isEqualByComparingTo("500.25");

		ResponseEntity<Map<String, Object>> withdrawal = post("/api/v1/accounts/" + accountId + "/withdrawals",
				Map.of("amount", 200.00, "description", "atm"));
		assertThat(withdrawal.getStatusCode().value()).isEqualTo(201);
		assertThat(money(withdrawal.getBody(), "balance")).isEqualByComparingTo("300.25");

		ResponseEntity<Map<String, Object>> overstated = post("/api/v1/accounts/" + accountId + "/withdrawals",
				Map.of("amount", 400.00));
		assertThat(overstated.getStatusCode().value()).isEqualTo(409);
		assertThat(overstated.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");

		ResponseEntity<Map<String, Object>> statement = get("/api/v1/accounts/" + accountId + "/statement");
		assertThat(statement.getStatusCode().value()).isEqualTo(200);
		@SuppressWarnings("unchecked")
		Map<String, Object> statementAccount = (Map<String, Object>) statement.getBody().get("account");
		assertThat(money(statementAccount, "balance")).isEqualByComparingTo("300.25");
		assertThat((List<?>) statement.getBody().get("entries")).hasSize(2);
	}

	@Test
	void invalidAmountIsRejectedWithProblemDetails() {
		String accountId = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();

		ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", -5));

		assertThat(response.getStatusCode().value()).isEqualTo(400);
		assertThat(response.getBody()).containsEntry("code", "VALIDATION_FAILED");
	}

	@Test
	void transferIsIdempotentAndKeepsBothBalancesCorrect() throws Exception {
		String from = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		String to = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		ResponseEntity<Map<String, Object>> funding = post("/api/v1/accounts/" + from + "/deposits",
				Map.of("amount", 1000));
		assertThat(funding.getStatusCode().value()).as("funding: %s", funding.getBody()).isEqualTo(201);

		String key = "transfer-" + UUID.randomUUID();
		Map<String, Object> request = Map.of("fromAccountId", from, "toAccountId", to, "amount", 300,
				"description", "rent");

		ResponseEntity<Map<String, Object>> first = post("/api/v1/transfers", request, key);
		assertThat(first.getStatusCode().value()).as("transfer: %s", first.getBody()).isEqualTo(201);
		assertThat(first.getBody()).containsEntry("replayed", false);
		assertThat(money(first.getBody(), "fromBalance")).isEqualByComparingTo("700");
		assertThat(money(first.getBody(), "toBalance")).isEqualByComparingTo("300");

		ResponseEntity<Map<String, Object>> replay = post("/api/v1/transfers", request, key);
		assertThat(replay.getStatusCode().value()).isEqualTo(200);
		assertThat(replay.getBody()).containsEntry("replayed", true);
		assertThat(replay.getBody().get("entryId")).isEqualTo(first.getBody().get("entryId"));
		assertThat(money(replay.getBody(), "fromBalance")).isEqualByComparingTo("700");

		Map<String, Object> differentAmount = Map.of("fromAccountId", from, "toAccountId", to, "amount", 301);
		ResponseEntity<Map<String, Object>> reused = post("/api/v1/transfers", differentAmount, key);
		assertThat(reused.getStatusCode().value()).isEqualTo(409);
		assertThat(reused.getBody()).containsEntry("code", "IDEMPOTENCY_KEY_REUSED");

		assertThat(money(get("/api/v1/accounts/" + from).getBody(), "balance")).isEqualByComparingTo("700");
		assertThat(money(get("/api/v1/accounts/" + to).getBody(), "balance")).isEqualByComparingTo("300");
	}

	@Test
	void transfersWorkInBothDirections() {
		String first = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		String second = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		post("/api/v1/accounts/" + first + "/deposits", Map.of("amount", 1000));
		post("/api/v1/accounts/" + second + "/deposits", Map.of("amount", 1000));

		ResponseEntity<Map<String, Object>> forward = post("/api/v1/transfers",
				Map.of("fromAccountId", first, "toAccountId", second, "amount", 100));
		assertThat(forward.getStatusCode().value()).as("forward: %s", forward.getBody()).isEqualTo(201);
		assertThat(money(forward.getBody(), "fromBalance")).isEqualByComparingTo("900");

		ResponseEntity<Map<String, Object>> backward = post("/api/v1/transfers",
				Map.of("fromAccountId", second, "toAccountId", first, "amount", 100));
		assertThat(backward.getStatusCode().value()).as("backward: %s", backward.getBody()).isEqualTo(201);
		assertThat(money(backward.getBody(), "fromBalance")).isEqualByComparingTo("1000");

		assertThat(money(get("/api/v1/accounts/" + first).getBody(), "balance")).isEqualByComparingTo("1000");
		assertThat(money(get("/api/v1/accounts/" + second).getBody(), "balance")).isEqualByComparingTo("1000");
	}

	@Test
	void concurrentWithdrawalsCannotOverdrawTheAccount() throws Exception {
		String accountId = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 1000));

		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			CountDownLatch start = new CountDownLatch(1);
			Callable<Integer> withdraw = () -> {
				start.await(10, TimeUnit.SECONDS);
				return post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 600))
						.getStatusCode().value();
			};
			Future<Integer> first = pool.submit(withdraw);
			Future<Integer> second = pool.submit(withdraw);
			start.countDown();

			List<Integer> statuses = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
			assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		}
		finally {
			pool.shutdownNow();
		}

		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance")).isEqualByComparingTo("400");
	}

	@Test
	void trialBalanceAlwaysBalances() {
		String accountId = openAccount(createCustomer().get("id").toString(), "INR").get("id").toString();
		post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 123.45));
		post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 23.45));

		ResponseEntity<Map<String, Object>> report = get("/api/v1/reports/trial-balance");
		assertThat(report.getStatusCode().value()).isEqualTo(200);
		assertThat(report.getBody()).containsEntry("balanced", true);
		assertThat(money(report.getBody(), "difference")).isEqualByComparingTo("0");
		assertThat(money(report.getBody(), "totalDebit")).isEqualByComparingTo(money(report.getBody(), "totalCredit"));
	}

	private Map<String, Object> createCustomer() {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/customers",
				Map.of("firstName", "Asha", "lastName", "Rao",
						"email", "asha." + UUID.randomUUID() + "@example.com"));
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private Map<String, Object> openAccount(String customerId, String currency) {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts",
				Map.of("customerId", customerId, "type", "CHECKING", "currency", currency));
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private ResponseEntity<Map<String, Object>> get(String path) {
		return this.client.get().uri(path)
				.header(HttpHeaders.COOKIE, this.sessionCookie)
				.retrieve()
				.toEntity(JSON);
	}

	private ResponseEntity<Map<String, Object>> post(String path, Object body) {
		return post(path, body, null);
	}

	private ResponseEntity<Map<String, Object>> post(String path, Object body, String idempotencyKey) {
		RestClient.RequestBodySpec spec = this.client.post().uri(path)
				.header(HttpHeaders.COOKIE, this.sessionCookie)
				.contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON);
		if (idempotencyKey != null) {
			spec = spec.header("Idempotency-Key", idempotencyKey);
		}
		return spec.body(body).retrieve().toEntity(JSON);
	}

	private BigDecimal money(Map<String, Object> body, String field) {
		assertThat(body).as("response body").containsKey(field);
		return new BigDecimal(body.get(field).toString());
	}

}
