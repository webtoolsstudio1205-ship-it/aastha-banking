package com.aastha.banking;

import java.math.BigDecimal;
import java.util.List;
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
 * End-to-end coverage for reversal/void entries and manual adjustments: opposite
 * journal lines, reason codes, reversal links, overdraft behaviour, balances and
 * the audit trail.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ReversalsAndAdjustmentsIntegrationTests {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
	};

	@Value("${local.server.port}")
	private int port;

	private RestClient client;

	private String adminCookie;

	@BeforeEach
	void setUp() {
		this.client = RestClient.builder()
			.baseUrl("http://localhost:" + this.port)
			.defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
			})
			.build();
		this.adminCookie = loginCookie("admin", "admin");
	}

	@Test
	void reversalPostsOppositeEntryAndPreventsDoubleReversal() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString());
		String accountId = account.get("id").toString();
		String glCode = account.get("accountNumber").toString();

		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 500.25, "description", "cash deposit"));
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		String originalId = deposit.getBody().get("entryId").toString();
		String originalReference = deposit.getBody().get("reference").toString();

		ResponseEntity<Map<String, Object>> reversal = post(
				"/api/v1/journal-entries/" + originalId + "/reverse",
				Map.of("reasonCode", "DUPLICATE_POSTING", "description", "duplicate cash deposit"));
		assertThat(reversal.getStatusCode().value()).as("reversal: %s", reversal.getBody()).isEqualTo(201);
		assertThat(reversal.getBody()).containsEntry("kind", "REVERSAL")
			.containsEntry("reasonCode", "DUPLICATE_POSTING")
			.containsEntry("reversalOfEntryId", originalId);
		assertThat(reversal.getBody().get("reference").toString()).startsWith("REV-");
		String reversalId = reversal.getBody().get("id").toString();

		List<Map<String, Object>> lines = lines(reversal.getBody());
		assertThat(lines).hasSize(2);
		assertThat(line(lines, "1000")).containsEntry("direction", "CREDIT");
		assertThat(new BigDecimal(line(lines, "1000").get("amount").toString())).isEqualByComparingTo("500.25");
		assertThat(line(lines, glCode)).containsEntry("direction", "DEBIT");
		assertThat(new BigDecimal(line(lines, glCode).get("amount").toString())).isEqualByComparingTo("500.25");

		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance")).isEqualByComparingTo("0.00");

		List<Map<String, Object>> journal = getList("/api/v1/journal-entries?limit=200").getBody();
		assertThat(journal).isNotNull();
		Map<String, Object> original = findEntry(journal, originalId);
		assertThat(original).containsEntry("reversedByEntryId", reversalId)
			.containsEntry("reversedByReference", reversal.getBody().get("reference"));

		ResponseEntity<Map<String, Object>> again = post(
				"/api/v1/journal-entries/" + originalId + "/reverse", Map.of("reasonCode", "WRONG_AMOUNT"));
		assertThat(again.getStatusCode().value()).isEqualTo(409);
		assertThat(again.getBody()).containsEntry("code", "ENTRY_ALREADY_REVERSED");

		ResponseEntity<Map<String, Object>> reverseReversal = post(
				"/api/v1/journal-entries/" + reversalId + "/reverse", Map.of("reasonCode", "WRONG_AMOUNT"));
		assertThat(reverseReversal.getStatusCode().value()).isEqualTo(409);
		assertThat(reverseReversal.getBody()).containsEntry("code", "CANNOT_REVERSE_REVERSAL");

		ResponseEntity<Map<String, Object>> missing = post(
				"/api/v1/journal-entries/" + UUID.randomUUID() + "/reverse", Map.of("reasonCode", "OTHER"));
		assertThat(missing.getStatusCode().value()).isEqualTo(404);

		ResponseEntity<Map<String, Object>> badReason = post(
				"/api/v1/journal-entries/" + originalId + "/reverse", Map.of("reasonCode", "NOT_A_REASON"));
		assertThat(badReason.getStatusCode().value()).isEqualTo(400);
		assertThat(badReason.getBody()).containsEntry("code", "INVALID_REASON_CODE");

		ResponseEntity<Map<String, Object>> missingReason = post(
				"/api/v1/journal-entries/" + originalId + "/reverse", Map.of("description", "no reason"));
		assertThat(missingReason.getStatusCode().value()).isEqualTo(400);
		assertThat(missingReason.getBody()).containsEntry("code", "VALIDATION_FAILED");

		ResponseEntity<Map<String, Object>> trial = get("/api/v1/reports/trial-balance");
		assertThat(trial.getBody()).containsEntry("balanced", true);

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> audit = findAudit(logs, "REVERSAL", reversalId);
		assertThat(audit).containsEntry("actorUsername", "admin").containsEntry("entityType", "JOURNAL_ENTRY");
		assertThat(new BigDecimal(audit.get("amount").toString())).isEqualByComparingTo("500.25");
		assertThat(audit.get("detail").toString()).contains(originalReference).contains("DUPLICATE_POSTING");
	}

	@Test
	void transferReversalRestoresBothBalances() {
		String from = openAccount(createCustomer().get("id").toString()).get("id").toString();
		String to = openAccount(createCustomer().get("id").toString()).get("id").toString();
		assertThat(post("/api/v1/accounts/" + from + "/deposits", Map.of("amount", 1000))
			.getStatusCode().value()).isEqualTo(201);

		ResponseEntity<Map<String, Object>> transfer = post("/api/v1/transfers",
				Map.of("fromAccountId", from, "toAccountId", to, "amount", 300, "description", "rent"),
				"reverse-transfer-" + UUID.randomUUID());
		assertThat(transfer.getStatusCode().value()).isEqualTo(201);
		String entryId = transfer.getBody().get("entryId").toString();

		assertThat(money(get("/api/v1/accounts/" + from).getBody(), "balance")).isEqualByComparingTo("700");
		assertThat(money(get("/api/v1/accounts/" + to).getBody(), "balance")).isEqualByComparingTo("300");

		ResponseEntity<Map<String, Object>> reversal = post("/api/v1/journal-entries/" + entryId + "/reverse",
				Map.of("reasonCode", "WRONG_ACCOUNT", "description", "posted to the wrong account"));
		assertThat(reversal.getStatusCode().value()).as("reversal: %s", reversal.getBody()).isEqualTo(201);

		assertThat(money(get("/api/v1/accounts/" + from).getBody(), "balance")).isEqualByComparingTo("1000");
		assertThat(money(get("/api/v1/accounts/" + to).getBody(), "balance")).isEqualByComparingTo("0");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void reversingASpentDepositCanOverdrawTheAccount() {
		String accountId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 500));
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		String entryId = deposit.getBody().get("entryId").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 400))
			.getStatusCode().value()).isEqualTo(201);

		ResponseEntity<Map<String, Object>> reversal = post("/api/v1/journal-entries/" + entryId + "/reverse",
				Map.of("reasonCode", "DUPLICATE_POSTING"));
		assertThat(reversal.getStatusCode().value()).isEqualTo(201);
		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance"))
			.isEqualByComparingTo("-400.00");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void manualAdjustmentsCreditAndDebitTheAccountWithReasonCodes() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString());
		String accountId = account.get("id").toString();
		String glCode = account.get("accountNumber").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 100))
			.getStatusCode().value()).isEqualTo(201);

		ResponseEntity<Map<String, Object>> credit = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 25.50, "reasonCode", "CUSTOMER_REQUEST",
						"description", "goodwill correction"));
		assertThat(credit.getStatusCode().value()).as("credit adjustment: %s", credit.getBody()).isEqualTo(201);
		assertThat(credit.getBody()).containsEntry("kind", "ADJUSTMENT")
			.containsEntry("reasonCode", "CUSTOMER_REQUEST");
		assertThat(credit.getBody().get("reference").toString()).startsWith("ADJ-");
		String creditId = credit.getBody().get("id").toString();
		assertThat(line(lines(credit.getBody()), "1990")).containsEntry("direction", "DEBIT");
		assertThat(line(lines(credit.getBody()), glCode)).containsEntry("direction", "CREDIT");
		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance"))
			.isEqualByComparingTo("125.50");

		ResponseEntity<Map<String, Object>> debit = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "DEBIT", "amount", 20.25, "reasonCode", "WRONG_AMOUNT"));
		assertThat(debit.getStatusCode().value()).as("debit adjustment: %s", debit.getBody()).isEqualTo(201);
		String debitId = debit.getBody().get("id").toString();
		assertThat(line(lines(debit.getBody()), glCode)).containsEntry("direction", "DEBIT");
		assertThat(line(lines(debit.getBody()), "1990")).containsEntry("direction", "CREDIT");
		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance"))
			.isEqualByComparingTo("105.25");

		ResponseEntity<Map<String, Object>> overdrawn = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "DEBIT", "amount", 200, "reasonCode", "WRONG_AMOUNT"));
		assertThat(overdrawn.getStatusCode().value()).isEqualTo(409);
		assertThat(overdrawn.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");
		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance"))
			.isEqualByComparingTo("105.25");

		ResponseEntity<Map<String, Object>> badReason = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 5, "reasonCode", "NOT_A_REASON"));
		assertThat(badReason.getStatusCode().value()).isEqualTo(400);
		assertThat(badReason.getBody()).containsEntry("code", "INVALID_REASON_CODE");

		ResponseEntity<Map<String, Object>> negative = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", -5, "reasonCode", "OTHER"));
		assertThat(negative.getStatusCode().value()).isEqualTo(400);
		assertThat(negative.getBody()).containsEntry("code", "VALIDATION_FAILED");

		ResponseEntity<Map<String, Object>> missingDirection = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("amount", 5, "reasonCode", "OTHER"));
		assertThat(missingDirection.getStatusCode().value()).isEqualTo(400);
		assertThat(missingDirection.getBody()).containsEntry("code", "VALIDATION_FAILED");

		ResponseEntity<Map<String, Object>> unknownAccount = post(
				"/api/v1/accounts/" + UUID.randomUUID() + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 5, "reasonCode", "OTHER"));
		assertThat(unknownAccount.getStatusCode().value()).isEqualTo(404);

		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> creditAudit = findAudit(logs, "ADJUSTMENT", creditId);
		assertThat(creditAudit).containsEntry("actorUsername", "admin").containsEntry("currency", "INR");
		assertThat(new BigDecimal(creditAudit.get("amount").toString())).isEqualByComparingTo("25.50");
		assertThat(creditAudit.get("detail").toString()).contains("CUSTOMER_REQUEST").contains("goodwill");
		Map<String, Object> debitAudit = findAudit(logs, "ADJUSTMENT", debitId);
		assertThat(new BigDecimal(debitAudit.get("amount").toString())).isEqualByComparingTo("20.25");
	}

	private Map<String, Object> createCustomer() {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/customers",
				Map.of("firstName", "Asha", "lastName", "Rao",
						"email", "asha." + UUID.randomUUID() + "@example.com"));
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private Map<String, Object> openAccount(String customerId) {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts",
				Map.of("customerId", customerId, "type", "CHECKING", "currency", "INR"));
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private ResponseEntity<Map<String, Object>> login(String username, String password) {
		return this.client.post()
			.uri("/api/v1/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("username", username, "password", password))
			.retrieve()
			.toEntity(JSON);
	}

	private String loginCookie(String username, String password) {
		ResponseEntity<Map<String, Object>> response = login(username, password);
		assertThat(response.getStatusCode().value()).as("login %s", username).isEqualTo(200);
		String setCookie = response.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
		assertThat(setCookie).isNotNull();
		return setCookie.split(";", 2)[0];
	}

	private ResponseEntity<Map<String, Object>> get(String path) {
		return this.client.get()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.retrieve()
			.toEntity(JSON);
	}

	private ResponseEntity<List<Map<String, Object>>> getList(String path) {
		return this.client.get()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.retrieve()
			.toEntity(LIST);
	}

	private ResponseEntity<Map<String, Object>> post(String path, Object body) {
		return post(path, body, null);
	}

	private ResponseEntity<Map<String, Object>> post(String path, Object body, String idempotencyKey) {
		RestClient.RequestBodySpec spec = this.client.post()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON);
		if (idempotencyKey != null) {
			spec = spec.header("Idempotency-Key", idempotencyKey);
		}
		return spec.body(body).retrieve().toEntity(JSON);
	}

	private static List<Map<String, Object>> lines(Map<String, Object> entry) {
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> lines = (List<Map<String, Object>>) entry.get("lines");
		return lines;
	}

	private static Map<String, Object> line(List<Map<String, Object>> lines, String glCode) {
		return lines.stream()
			.filter((line) -> glCode.equals(line.get("glCode")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No journal line for GL " + glCode));
	}

	private static Map<String, Object> findEntry(List<Map<String, Object>> entries, String id) {
		return entries.stream()
			.filter((entry) -> id.equals(entry.get("id")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No journal entry " + id));
	}

	private static Map<String, Object> findAudit(List<Map<String, Object>> logs, String action, String entityId) {
		return logs.stream()
			.filter((row) -> action.equals(row.get("action")) && entityId.equals(row.get("entityId")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No audit row " + action + " for " + entityId));
	}

	private static BigDecimal money(Map<String, Object> body, String field) {
		assertThat(body).as("response body").containsKey(field);
		return new BigDecimal(body.get(field).toString());
	}

}
