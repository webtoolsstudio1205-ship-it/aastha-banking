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
 * End-to-end coverage for roles ({@code ADMIN}, {@code TELLER}, {@code AUDITOR}),
 * user management and the append-only audit log written by money-moving services.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RolesAndAuditIntegrationTests {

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
	void adminManagesUsersAndOtherRolesAreDenied() {
		ResponseEntity<List<Map<String, Object>>> users = getList("/api/v1/users", this.adminCookie);
		assertThat(users.getStatusCode().value()).isEqualTo(200);
		assertThat(users.getBody()).anySatisfy((user) -> {
			assertThat(user).containsEntry("username", "admin").containsEntry("role", "ADMIN");
		});
		assertThat(users.getBody()).noneSatisfy((user) -> assertThat(user).containsKey("passwordHash"));

		String suffix = suffix();
		String tellerName = "teller-" + suffix;
		ResponseEntity<Map<String, Object>> created = createUser(this.adminCookie, tellerName, "TellerPass!23", "TELLER");
		assertThat(created.getStatusCode().value()).isEqualTo(201);
		assertThat(created.getBody()).containsEntry("username", tellerName)
			.containsEntry("role", "TELLER")
			.containsEntry("enabled", true)
			.doesNotContainKeys("passwordHash", "password");
		String tellerId = created.getBody().get("id").toString();

		ResponseEntity<Map<String, Object>> duplicate = createUser(this.adminCookie, tellerName, "TellerPass!23",
				"TELLER");
		assertThat(duplicate.getStatusCode().value()).isEqualTo(409);
		assertThat(duplicate.getBody()).containsEntry("code", "USERNAME_IN_USE");

		String tellerCookie = loginCookie(tellerName, "TellerPass!23");
		ResponseEntity<Map<String, Object>> tellerUsers = get("/api/v1/users", tellerCookie);
		assertThat(tellerUsers.getStatusCode().value()).isEqualTo(403);
		assertThat(tellerUsers.getBody()).containsEntry("code", "FORBIDDEN");

		String auditorCookie = loginCookie(createUser(this.adminCookie, "auditor-" + suffix, "AuditPass!23",
				"AUDITOR").getBody().get("username").toString(), "AuditPass!23");
		ResponseEntity<Map<String, Object>> auditorUsers = get("/api/v1/users", auditorCookie);
		assertThat(auditorUsers.getStatusCode().value()).isEqualTo(403);

		ResponseEntity<Map<String, Object>> weakReset = patch("/api/v1/users/" + tellerId,
				Map.of("password", "short"), this.adminCookie);
		assertThat(weakReset.getStatusCode().value()).isEqualTo(400);

		ResponseEntity<Map<String, Object>> disabled = patch("/api/v1/users/" + tellerId,
				Map.of("enabled", false), this.adminCookie);
		assertThat(disabled.getStatusCode().value()).isEqualTo(200);
		assertThat(disabled.getBody()).containsEntry("enabled", false);

		ResponseEntity<Map<String, Object>> disabledLogin = login(tellerName, "TellerPass!23");
		assertThat(disabledLogin.getStatusCode().value()).isEqualTo(401);
		assertThat(disabledLogin.getBody()).containsEntry("code", "INVALID_CREDENTIALS");

		ResponseEntity<Map<String, Object>> oldSession = get("/api/v1/customers", tellerCookie);
		assertThat(oldSession.getStatusCode().value()).isEqualTo(401);
	}

	@Test
	void rolesEnforceReadAndWriteAccess() {
		String suffix = suffix();
		String tellerCookie = loginCookie(createUser(this.adminCookie, "teller-" + suffix, "TellerPass!23",
				"TELLER").getBody().get("username").toString(), "TellerPass!23");
		String auditorCookie = loginCookie(createUser(this.adminCookie, "auditor-" + suffix, "AuditPass!23",
				"AUDITOR").getBody().get("username").toString(), "AuditPass!23");

		Map<String, Object> customer = createCustomer(this.adminCookie);
		String accountId = openAccount(this.adminCookie, customer.get("id").toString());

		ResponseEntity<Map<String, Object>> tellerDeposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 250), tellerCookie);
		assertThat(tellerDeposit.getStatusCode().value()).isEqualTo(201);
		ResponseEntity<Map<String, Object>> tellerAdjustment = post(
				"/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 10, "reasonCode", "CUSTOMER_REQUEST"), tellerCookie);
		assertThat(tellerAdjustment.getStatusCode().value()).isEqualTo(201);
		ResponseEntity<Map<String, Object>> tellerHold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 10, "reason", "Teller hold"), tellerCookie);
		assertThat(tellerHold.getStatusCode().value()).isEqualTo(201);
		ResponseEntity<Map<String, Object>> tellerFreeze = post("/api/v1/accounts/" + accountId + "/freeze",
				Map.of("reason", "Teller review"), tellerCookie);
		assertThat(tellerFreeze.getStatusCode().value()).isEqualTo(200);
		assertThat(tellerFreeze.getBody()).containsEntry("status", "FROZEN");
		ResponseEntity<Map<String, Object>> tellerUnfreeze = post("/api/v1/accounts/" + accountId + "/unfreeze",
				Map.of("reason", "Teller review done"), tellerCookie);
		assertThat(tellerUnfreeze.getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> tellerFee = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 5, "description", "Teller fee"), tellerCookie);
		assertThat(tellerFee.getStatusCode().value()).isEqualTo(201);
		String savingsId = openAccountOfType(this.adminCookie, customer.get("id").toString(), "SAVINGS");
		ResponseEntity<Map<String, Object>> tellerRate = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 2.5), tellerCookie);
		assertThat(tellerRate.getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> tellerAccrual = post("/api/v1/interest/accruals",
				Map.of("date", java.time.LocalDate.now(java.time.ZoneOffset.UTC).toString()), tellerCookie);
		assertThat(tellerAccrual.getStatusCode().value()).isEqualTo(200);

		assertThat(getList("/api/v1/customers", tellerCookie).getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> tellerAudit = get("/api/v1/audit-logs", tellerCookie);
		assertThat(tellerAudit.getStatusCode().value()).isEqualTo(403);
		assertThat(tellerAudit.getBody()).containsEntry("code", "FORBIDDEN");

		assertThat(getList("/api/v1/customers", auditorCookie).getStatusCode().value()).isEqualTo(200);
		assertThat(getList("/api/v1/accounts", auditorCookie).getStatusCode().value()).isEqualTo(200);
		assertThat(getList("/api/v1/journal-entries", auditorCookie).getStatusCode().value()).isEqualTo(200);
		ResponseEntity<List<Map<String, Object>>> auditorAudit = getList("/api/v1/audit-logs", auditorCookie);
		assertThat(auditorAudit.getStatusCode().value()).isEqualTo(200);
		assertThat(auditorAudit.getBody()).isNotEmpty();

		ResponseEntity<Map<String, Object>> auditorWrite = post("/api/v1/customers",
				Map.of("firstName", "No", "lastName", "Write",
						"email", "auditor." + suffix + "@example.com"), auditorCookie);
		assertThat(auditorWrite.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorWrite.getBody()).containsEntry("code", "FORBIDDEN");

		ResponseEntity<Map<String, Object>> auditorDeposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 10), auditorCookie);
		assertThat(auditorDeposit.getStatusCode().value()).isEqualTo(403);

		ResponseEntity<Map<String, Object>> auditorAdjustment = post(
				"/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 10, "reasonCode", "OTHER"), auditorCookie);
		assertThat(auditorAdjustment.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorAdjustment.getBody()).containsEntry("code", "FORBIDDEN");

		String tellerDepositEntry = tellerDeposit.getBody().get("entryId").toString();
		ResponseEntity<Map<String, Object>> auditorReversal = post(
				"/api/v1/journal-entries/" + tellerDepositEntry + "/reverse",
				Map.of("reasonCode", "OTHER"), auditorCookie);
		assertThat(auditorReversal.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorReversal.getBody()).containsEntry("code", "FORBIDDEN");

		String tellerHoldId = tellerHold.getBody().get("id").toString();
		ResponseEntity<Map<String, Object>> auditorFreeze = post("/api/v1/accounts/" + accountId + "/freeze",
				Map.of("reason", "No"), auditorCookie);
		assertThat(auditorFreeze.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorFreeze.getBody()).containsEntry("code", "FORBIDDEN");
		ResponseEntity<Map<String, Object>> auditorHold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 5, "reason", "No"), auditorCookie);
		assertThat(auditorHold.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorHold.getBody()).containsEntry("code", "FORBIDDEN");
		ResponseEntity<Map<String, Object>> auditorRelease = post("/api/v1/holds/" + tellerHoldId + "/release",
				Map.of("reason", "No"), auditorCookie);
		assertThat(auditorRelease.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorRelease.getBody()).containsEntry("code", "FORBIDDEN");
		assertThat(getList("/api/v1/accounts/" + accountId + "/holds", auditorCookie).getStatusCode().value())
			.isEqualTo(200);
		assertThat(getList("/api/v1/interest/accruals", auditorCookie).getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> auditorFee = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 5), auditorCookie);
		assertThat(auditorFee.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorFee.getBody()).containsEntry("code", "FORBIDDEN");
		ResponseEntity<Map<String, Object>> auditorRate = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 3.5), auditorCookie);
		assertThat(auditorRate.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorRate.getBody()).containsEntry("code", "FORBIDDEN");
		ResponseEntity<Map<String, Object>> auditorAccrual = post("/api/v1/interest/accruals", Map.of(), auditorCookie);
		assertThat(auditorAccrual.getStatusCode().value()).isEqualTo(403);
		assertThat(auditorAccrual.getBody()).containsEntry("code", "FORBIDDEN");
	}

	@Test
	void auditorCanChangeOwnPasswordAndAllSessionsAreRevoked() {
		String suffix = suffix();
		String auditorName = createUser(this.adminCookie, "auditor-" + suffix, "OldPass!123", "AUDITOR")
			.getBody().get("username").toString();
		String cookie = loginCookie(auditorName, "OldPass!123");

		ResponseEntity<Map<String, Object>> changed = post("/api/v1/auth/change-password",
				Map.of("currentPassword", "OldPass!123", "newPassword", "NewPass!456"), cookie);
		assertThat(changed.getStatusCode().value()).isEqualTo(200);
		assertThat(changed.getBody()).containsEntry("reauthenticate", true);

		assertThat(get("/api/v1/customers", cookie).getStatusCode().value()).isEqualTo(401);
		assertThat(login(auditorName, "OldPass!123").getStatusCode().value()).isEqualTo(401);
		assertThat(login(auditorName, "NewPass!456").getStatusCode().value()).isEqualTo(200);
	}

	@Test
	void moneyMovementsWriteAuditRowsWithActorAndAmount() {
		String suffix = suffix();
		String tellerName = createUser(this.adminCookie, "teller-" + suffix, "TellerPass!23", "TELLER")
			.getBody().get("username").toString();
		String tellerCookie = loginCookie(tellerName, "TellerPass!23");

		Map<String, Object> customer = createCustomer(this.adminCookie);
		String customerId = customer.get("id").toString();
		String fromId = openAccount(this.adminCookie, customerId);
		String toId = openAccount(this.adminCookie, customerId);

		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + fromId + "/deposits",
				Map.of("amount", 510.25, "description", "cash"), tellerCookie);
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		String depositEntryId = deposit.getBody().get("entryId").toString();

		ResponseEntity<Map<String, Object>> withdrawal = post("/api/v1/accounts/" + fromId + "/withdrawals",
				Map.of("amount", 10.25, "description", "atm"), tellerCookie);
		assertThat(withdrawal.getStatusCode().value()).isEqualTo(201);
		String withdrawalEntryId = withdrawal.getBody().get("entryId").toString();

		RestClient.RequestBodySpec transferSpec = this.client.post().uri("/api/v1/transfers")
			.header(HttpHeaders.COOKIE, tellerCookie)
			.header("Idempotency-Key", "audit-" + suffix)
			.contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("fromAccountId", fromId, "toAccountId", toId, "amount", 100.00,
					"description", "rent"));
		ResponseEntity<Map<String, Object>> transfer = transferSpec.retrieve().toEntity(JSON);
		assertThat(transfer.getStatusCode().value()).isEqualTo(201);
		String transferEntryId = transfer.getBody().get("entryId").toString();

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500", this.adminCookie).getBody();
		assertThat(logs).isNotNull();

		Map<String, Object> customerRow = findRow(logs, "CUSTOMER_CREATED", customerId);
		assertThat(customerRow).containsEntry("actorUsername", "admin").containsEntry("actorRole", "ADMIN")
			.containsEntry("entityType", "CUSTOMER");

		Map<String, Object> accountRow = findRow(logs, "ACCOUNT_OPENED", fromId);
		assertThat(accountRow).containsEntry("actorUsername", "admin");

		Map<String, Object> depositRow = findRow(logs, "DEPOSIT", depositEntryId);
		assertThat(depositRow).containsEntry("actorUsername", tellerName).containsEntry("actorRole", "TELLER")
			.containsEntry("entityType", "JOURNAL_ENTRY").containsEntry("currency", "INR");
		assertThat(new BigDecimal(depositRow.get("amount").toString())).isEqualByComparingTo("510.25");
		assertThat(depositRow.get("detail").toString()).contains("cash");

		Map<String, Object> withdrawalRow = findRow(logs, "WITHDRAWAL", withdrawalEntryId);
		assertThat(withdrawalRow).containsEntry("actorUsername", tellerName);
		assertThat(new BigDecimal(withdrawalRow.get("amount").toString())).isEqualByComparingTo("10.25");

		Map<String, Object> transferRow = findRow(logs, "TRANSFER", transferEntryId);
		assertThat(transferRow).containsEntry("actorUsername", tellerName).containsEntry("actorRole", "TELLER");
		assertThat(new BigDecimal(transferRow.get("amount").toString())).isEqualByComparingTo("100.00");
		long transferCount = logs.stream()
			.filter((row) -> "TRANSFER".equals(row.get("action")) && transferEntryId.equals(row.get("entityId")))
			.count();
		assertThat(transferCount).isEqualTo(1);
	}

	@Test
	void failedLoginIsAuditedWithAttemptedUsername() {
		String ghost = "ghost-" + suffix();
		ResponseEntity<Map<String, Object>> response = login(ghost, "wrong-password");
		assertThat(response.getStatusCode().value()).isEqualTo(401);

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500", this.adminCookie).getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> row = logs.stream()
			.filter((entry) -> "LOGIN_FAILED".equals(entry.get("action"))
					&& ghost.equals(entry.get("actorUsername")))
			.findFirst()
			.orElseThrow();
		assertThat(row).containsEntry("entityType", "USER").containsEntry("detail", "Invalid username or password");
		assertThat(row.get("actorUserId")).isNull();
	}

	private Map<String, Object> findRow(List<Map<String, Object>> logs, String action, String entityId) {
		return logs.stream()
			.filter((row) -> action.equals(row.get("action")) && entityId.equals(row.get("entityId")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("No audit row " + action + " for " + entityId));
	}

	private Map<String, Object> createCustomer(String cookie) {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/customers",
				Map.of("firstName", "Asha", "lastName", "Rao",
						"email", "asha." + UUID.randomUUID() + "@example.com"), cookie);
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private String openAccount(String cookie, String customerId) {
		return openAccountOfType(cookie, customerId, "CHECKING");
	}

	private String openAccountOfType(String cookie, String customerId, String type) {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts",
				Map.of("customerId", customerId, "type", type, "currency", "INR"), cookie);
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody().get("id").toString();
	}

	private ResponseEntity<Map<String, Object>> createUser(String cookie, String username, String password,
			String role) {
		return post("/api/v1/users", Map.of("username", username, "password", password, "role", role), cookie);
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

	private ResponseEntity<Map<String, Object>> get(String path, String cookie) {
		return this.client.get()
			.uri(path)
			.header(HttpHeaders.COOKIE, cookie)
			.retrieve()
			.toEntity(JSON);
	}

	private ResponseEntity<List<Map<String, Object>>> getList(String path, String cookie) {
		return this.client.get()
			.uri(path)
			.header(HttpHeaders.COOKIE, cookie)
			.retrieve()
			.toEntity(LIST);
	}

	private ResponseEntity<Map<String, Object>> post(String path, Object body, String cookie) {
		return this.client.post()
			.uri(path)
			.header(HttpHeaders.COOKIE, cookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.toEntity(JSON);
	}

	private ResponseEntity<Map<String, Object>> patch(String path, Object body, String cookie) {
		return this.client.patch()
			.uri(path)
			.header(HttpHeaders.COOKIE, cookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.toEntity(JSON);
	}

	private static String suffix() {
		return UUID.randomUUID().toString().substring(0, 8);
	}

}
