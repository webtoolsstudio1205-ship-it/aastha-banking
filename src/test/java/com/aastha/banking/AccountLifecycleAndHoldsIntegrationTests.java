package com.aastha.banking;

import java.math.BigDecimal;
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
 * End-to-end coverage for account lifecycle statuses (ACTIVE, FROZEN, DORMANT,
 * CLOSED) and available-balance holds: blocking/restoring movements, hold
 * reservation, release, closure invariants, concurrent holds/withdrawals, audit
 * rows and the untouched double-entry trial balance.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AccountLifecycleAndHoldsIntegrationTests {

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
	void freezeBlocksEveryMovementAndUnfreezeRestoresThem() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString());
		String accountId = account.get("id").toString();
		String otherId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 500));
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		String depositEntryId = deposit.getBody().get("entryId").toString();
		int journalCountBefore = journal().size();

		ResponseEntity<Map<String, Object>> missingReason = post("/api/v1/accounts/" + accountId + "/freeze",
				Map.of("reason", "   "));
		assertThat(missingReason.getStatusCode().value()).isEqualTo(400);
		assertThat(missingReason.getBody()).containsEntry("code", "VALIDATION_FAILED");

		ResponseEntity<Map<String, Object>> frozen = post("/api/v1/accounts/" + accountId + "/freeze",
				Map.of("reason", "Fraud review"));
		assertThat(frozen.getStatusCode().value()).isEqualTo(200);
		assertThat(frozen.getBody()).containsEntry("status", "FROZEN")
			.containsEntry("accountNumber", account.get("accountNumber"));
		assertThat(money(frozen.getBody(), "balance")).isEqualByComparingTo("500.00");
		assertThat(money(frozen.getBody(), "availableBalance")).isEqualByComparingTo("500.00");
		assertThat(money(frozen.getBody(), "heldAmount")).isEqualByComparingTo("0.00");

		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 10))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 10))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 10, "reasonCode", "OTHER")).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "DEBIT", "amount", 10, "reasonCode", "OTHER")).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/transfers",
				Map.of("fromAccountId", accountId, "toAccountId", otherId, "amount", 10)).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 10, "reason", "Should fail")).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/journal-entries/" + depositEntryId + "/reverse", Map.of("reasonCode", "OTHER"))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(journal()).hasSize(journalCountBefore);

		ResponseEntity<Map<String, Object>> secondFreeze = post("/api/v1/accounts/" + accountId + "/freeze",
				Map.of("reason", "Again"));
		assertThat(secondFreeze.getStatusCode().value()).isEqualTo(409);
		assertThat(secondFreeze.getBody()).containsEntry("code", "INVALID_ACCOUNT_STATUS");

		ResponseEntity<Map<String, Object>> unfrozen = post("/api/v1/accounts/" + accountId + "/unfreeze",
				Map.of("reason", "Review cleared"));
		assertThat(unfrozen.getStatusCode().value()).isEqualTo(200);
		assertThat(unfrozen.getBody()).containsEntry("status", "ACTIVE");

		ResponseEntity<Map<String, Object>> reversal = post(
				"/api/v1/journal-entries/" + depositEntryId + "/reverse", Map.of("reasonCode", "OTHER"));
		assertThat(reversal.getStatusCode().value()).as("reversal after unfreeze: %s", reversal.getBody())
			.isEqualTo(201);
		ResponseEntity<Map<String, Object>> after = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 10));
		assertThat(after.getStatusCode().value()).isEqualTo(201);
		assertThat(money(get("/api/v1/accounts/" + accountId).getBody(), "balance")).isEqualByComparingTo("10.00");

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> frozenAudit = findAudit(logs, "ACCOUNT_FROZEN", accountId);
		assertThat(frozenAudit).containsEntry("actorUsername", "admin")
			.containsEntry("entityType", "ACCOUNT")
			.containsEntry("currency", "INR");
		assertThat(frozenAudit.get("detail").toString()).contains("Fraud review");
		Map<String, Object> unfrozenAudit = findAudit(logs, "ACCOUNT_UNFROZEN", accountId);
		assertThat(unfrozenAudit.get("detail").toString()).contains("Review cleared");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void dormantBlocksMovementsUntilReactivated() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString());
		String accountId = account.get("id").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 200))
			.getStatusCode().value()).isEqualTo(201);

		ResponseEntity<Map<String, Object>> dormant = post("/api/v1/accounts/" + accountId + "/dormant",
				Map.of("reason", "No customer activity for 24 months"));
		assertThat(dormant.getStatusCode().value()).isEqualTo(200);
		assertThat(dormant.getBody()).containsEntry("status", "DORMANT");

		assertThat(post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 50))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 50))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/unfreeze", Map.of("reason", "Wrong action"))
			.getBody()).containsEntry("code", "INVALID_ACCOUNT_STATUS");
		assertThat(post("/api/v1/accounts/" + accountId + "/freeze", Map.of("reason", "Wrong action"))
			.getBody()).containsEntry("code", "INVALID_ACCOUNT_STATUS");

		ResponseEntity<Map<String, Object>> reactivated = post("/api/v1/accounts/" + accountId + "/reactivate",
				Map.of("reason", "Customer verified in branch"));
		assertThat(reactivated.getStatusCode().value()).isEqualTo(200);
		assertThat(reactivated.getBody()).containsEntry("status", "ACTIVE");

		ResponseEntity<Map<String, Object>> withdrawal = post("/api/v1/accounts/" + accountId + "/withdrawals",
				Map.of("amount", 50));
		assertThat(withdrawal.getStatusCode().value()).isEqualTo(201);
		assertThat(money(withdrawal.getBody(), "balance")).isEqualByComparingTo("150.00");

		ResponseEntity<Map<String, Object>> reactivateActive = post("/api/v1/accounts/" + accountId + "/reactivate",
				Map.of("reason", "Already active"));
		assertThat(reactivateActive.getStatusCode().value()).isEqualTo(409);
		assertThat(reactivateActive.getBody()).containsEntry("code", "INVALID_ACCOUNT_STATUS");

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		assertThat(findAudit(logs, "ACCOUNT_MARKED_DORMANT", accountId).get("detail").toString())
			.contains("No customer activity");
		assertThat(findAudit(logs, "ACCOUNT_REACTIVATED", accountId).get("detail").toString())
			.contains("Customer verified");
	}

	@Test
	void holdsReserveAvailableBalanceAndReleaseRestoresIt() {
		String accountId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		String otherId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 500))
			.getStatusCode().value()).isEqualTo(201);
		int entriesBeforeHolds = journal().size();

		ResponseEntity<Map<String, Object>> firstHold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 300, "reason", "Loan collateral"));
		assertThat(firstHold.getStatusCode().value()).as("hold: %s", firstHold.getBody()).isEqualTo(201);
		assertThat(firstHold.getBody()).containsEntry("status", "ACTIVE")
			.containsEntry("accountId", accountId)
			.containsEntry("reason", "Loan collateral");
		String firstHoldId = firstHold.getBody().get("id").toString();
		assertThat(firstHold.getBody().get("releasedAt")).isNull();
		assertThat(new BigDecimal(firstHold.getBody().get("amount").toString())).isEqualByComparingTo("300.00");

		Map<String, Object> account = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(account, "balance")).isEqualByComparingTo("500.00");
		assertThat(money(account, "heldAmount")).isEqualByComparingTo("300.00");
		assertThat(money(account, "availableBalance")).isEqualByComparingTo("200.00");

		List<Map<String, Object>> holds = getList("/api/v1/accounts/" + accountId + "/holds").getBody();
		assertThat(holds).hasSize(1);
		assertThat(holds.get(0)).containsEntry("id", firstHoldId).containsEntry("status", "ACTIVE");

		ResponseEntity<Map<String, Object>> overWithdrawal = post(
				"/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 250));
		assertThat(overWithdrawal.getStatusCode().value()).isEqualTo(409);
		assertThat(overWithdrawal.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");
		ResponseEntity<Map<String, Object>> overTransfer = post("/api/v1/transfers",
				Map.of("fromAccountId", accountId, "toAccountId", otherId, "amount", 250));
		assertThat(overTransfer.getStatusCode().value()).isEqualTo(409);
		assertThat(overTransfer.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");
		ResponseEntity<Map<String, Object>> overDebit = post(
				"/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "DEBIT", "amount", 250, "reasonCode", "OTHER"));
		assertThat(overDebit.getStatusCode().value()).isEqualTo(409);
		assertThat(overDebit.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");

		ResponseEntity<Map<String, Object>> withdrawal = post("/api/v1/accounts/" + accountId + "/withdrawals",
				Map.of("amount", 150));
		assertThat(withdrawal.getStatusCode().value()).isEqualTo(201);
		assertThat(money(withdrawal.getBody(), "balance")).isEqualByComparingTo("350.00");
		ResponseEntity<Map<String, Object>> credit = post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 20, "reasonCode", "CUSTOMER_REQUEST"));
		assertThat(credit.getStatusCode().value()).isEqualTo(201);
		Map<String, Object> afterCredit = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(afterCredit, "balance")).isEqualByComparingTo("370.00");
		assertThat(money(afterCredit, "heldAmount")).isEqualByComparingTo("300.00");
		assertThat(money(afterCredit, "availableBalance")).isEqualByComparingTo("70.00");

		ResponseEntity<Map<String, Object>> tooLarge = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 70.01, "reason", "Too much"));
		assertThat(tooLarge.getStatusCode().value()).isEqualTo(409);
		assertThat(tooLarge.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");
		ResponseEntity<Map<String, Object>> secondHold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 70, "reason", "Card pre-authorisation"));
		assertThat(secondHold.getStatusCode().value()).isEqualTo(201);
		String secondHoldId = secondHold.getBody().get("id").toString();
		Map<String, Object> fullyReserved = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(fullyReserved, "heldAmount")).isEqualByComparingTo("370.00");
		assertThat(money(fullyReserved, "availableBalance")).isEqualByComparingTo("0.00");

		ResponseEntity<Map<String, Object>> closeWithHolds = post("/api/v1/accounts/" + accountId + "/close",
				Map.of("reason", "Try closing"));
		assertThat(closeWithHolds.getStatusCode().value()).isEqualTo(409);
		assertThat(closeWithHolds.getBody()).containsEntry("code", "ACTIVE_HOLDS_EXIST");

		ResponseEntity<Map<String, Object>> released = post("/api/v1/holds/" + secondHoldId + "/release",
				Map.of("reason", "Pre-authorisation completed"));
		assertThat(released.getStatusCode().value()).isEqualTo(200);
		assertThat(released.getBody()).containsEntry("status", "RELEASED");
		assertThat(released.getBody().get("releasedAt")).isNotNull();
		Map<String, Object> afterRelease = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(afterRelease, "heldAmount")).isEqualByComparingTo("300.00");
		assertThat(money(afterRelease, "availableBalance")).isEqualByComparingTo("70.00");

		ResponseEntity<Map<String, Object>> releaseAgain = post("/api/v1/holds/" + secondHoldId + "/release",
				Map.of("reason", "Again"));
		assertThat(releaseAgain.getStatusCode().value()).isEqualTo(409);
		assertThat(releaseAgain.getBody()).containsEntry("code", "HOLD_ALREADY_RELEASED");
		ResponseEntity<Map<String, Object>> missingRelease = post(
				"/api/v1/holds/" + UUID.randomUUID() + "/release", Map.of("reason", "Missing"));
		assertThat(missingRelease.getStatusCode().value()).isEqualTo(404);

		ResponseEntity<Map<String, Object>> releaseFirst = post("/api/v1/holds/" + firstHoldId + "/release", null);
		assertThat(releaseFirst.getStatusCode().value()).isEqualTo(200);
		Map<String, Object> afterAllReleased = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(afterAllReleased, "heldAmount")).isEqualByComparingTo("0.00");
		assertThat(money(afterAllReleased, "availableBalance")).isEqualByComparingTo("370.00");

		List<Map<String, Object>> allHolds = getList("/api/v1/accounts/" + accountId + "/holds").getBody();
		assertThat(allHolds).hasSize(2);
		assertThat(allHolds).allSatisfy((hold) -> assertThat(hold).containsEntry("status", "RELEASED"));
		assertThat(journal()).hasSize(entriesBeforeHolds + 2);

		ResponseEntity<Map<String, Object>> badAmount = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", -5, "reason", "Invalid"));
		assertThat(badAmount.getStatusCode().value()).isEqualTo(400);
		assertThat(badAmount.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> missingReason = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 5));
		assertThat(missingReason.getStatusCode().value()).isEqualTo(400);
		assertThat(missingReason.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> unknownAccount = post(
				"/api/v1/accounts/" + UUID.randomUUID() + "/holds", Map.of("amount", 5, "reason", "No account"));
		assertThat(unknownAccount.getStatusCode().value()).isEqualTo(404);

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> placedAudit = findAudit(logs, "HOLD_PLACED", firstHoldId);
		assertThat(placedAudit).containsEntry("actorUsername", "admin")
			.containsEntry("entityType", "ACCOUNT_HOLD")
			.containsEntry("currency", "INR");
		assertThat(new BigDecimal(placedAudit.get("amount").toString())).isEqualByComparingTo("300.00");
		assertThat(placedAudit.get("detail").toString()).contains("Loan collateral");
		Map<String, Object> releasedAudit = findAudit(logs, "HOLD_RELEASED", secondHoldId);
		assertThat(releasedAudit.get("detail").toString()).contains("Pre-authorisation completed");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void closeRequiresNoHoldsAndZeroBalanceThenBlocksReopening() {
		String accountId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		ResponseEntity<Map<String, Object>> deposit = post("/api/v1/accounts/" + accountId + "/deposits",
				Map.of("amount", 100));
		assertThat(deposit.getStatusCode().value()).isEqualTo(201);
		String depositEntryId = deposit.getBody().get("entryId").toString();

		ResponseEntity<Map<String, Object>> hold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 100, "reason", "Closing check"));
		assertThat(hold.getStatusCode().value()).isEqualTo(201);
		String holdId = hold.getBody().get("id").toString();

		ResponseEntity<Map<String, Object>> heldClose = post("/api/v1/accounts/" + accountId + "/close",
				Map.of("reason", "Customer left"));
		assertThat(heldClose.getStatusCode().value()).isEqualTo(409);
		assertThat(heldClose.getBody()).containsEntry("code", "ACTIVE_HOLDS_EXIST");

		assertThat(post("/api/v1/holds/" + holdId + "/release", Map.of("reason", "Closing check done"))
			.getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> fundedClose = post("/api/v1/accounts/" + accountId + "/close",
				Map.of("reason", "Customer left"));
		assertThat(fundedClose.getStatusCode().value()).isEqualTo(409);
		assertThat(fundedClose.getBody()).containsEntry("code", "ACCOUNT_BALANCE_NOT_ZERO");

		assertThat(post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 100))
			.getStatusCode().value()).isEqualTo(201);
		ResponseEntity<Map<String, Object>> closed = post("/api/v1/accounts/" + accountId + "/close",
				Map.of("reason", "Customer left"));
		assertThat(closed.getStatusCode().value()).isEqualTo(200);
		assertThat(closed.getBody()).containsEntry("status", "CLOSED");
		assertThat(money(closed.getBody(), "balance")).isEqualByComparingTo("0.00");
		assertThat(money(closed.getBody(), "availableBalance")).isEqualByComparingTo("0.00");

		ResponseEntity<Map<String, Object>> closedAgain = post("/api/v1/accounts/" + accountId + "/close",
				Map.of("reason", "Again"));
		assertThat(closedAgain.getStatusCode().value()).isEqualTo(409);
		assertThat(closedAgain.getBody()).containsEntry("code", "ACCOUNT_ALREADY_CLOSED");
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 10)).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 10)).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/adjustments",
				Map.of("direction", "CREDIT", "amount", 10, "reasonCode", "OTHER")).getBody())
			.containsEntry("code", "ACCOUNT_NOT_ACTIVE");
		assertThat(post("/api/v1/accounts/" + accountId + "/freeze", Map.of("reason", "No")).getBody())
			.containsEntry("code", "INVALID_ACCOUNT_STATUS");
		assertThat(post("/api/v1/accounts/" + accountId + "/reactivate", Map.of("reason", "No")).getBody())
			.containsEntry("code", "INVALID_ACCOUNT_STATUS");
		assertThat(post("/api/v1/accounts/" + accountId + "/dormant", Map.of("reason", "No")).getBody())
			.containsEntry("code", "INVALID_ACCOUNT_STATUS");
		assertThat(post("/api/v1/journal-entries/" + depositEntryId + "/reverse", Map.of("reasonCode", "OTHER"))
			.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		assertThat(findAudit(logs, "ACCOUNT_CLOSED", accountId).get("detail").toString())
			.contains("Customer left");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void concurrentHoldAndWithdrawalNeverExceedAvailableBalance() throws Exception {
		String accountId = openAccount(createCustomer().get("id").toString()).get("id").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 1000))
			.getStatusCode().value()).isEqualTo(201);

		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			CountDownLatch start = new CountDownLatch(1);
			Callable<Integer> placeHold = () -> {
				start.await(10, TimeUnit.SECONDS);
				return post("/api/v1/accounts/" + accountId + "/holds",
						Map.of("amount", 700, "reason", "Concurrent hold")).getStatusCode().value();
			};
			Callable<Integer> withdraw = () -> {
				start.await(10, TimeUnit.SECONDS);
				return post("/api/v1/accounts/" + accountId + "/withdrawals", Map.of("amount", 700))
					.getStatusCode().value();
			};
			Future<Integer> holdFuture = pool.submit(placeHold);
			Future<Integer> withdrawalFuture = pool.submit(withdraw);
			start.countDown();

			List<Integer> statuses = List.of(holdFuture.get(30, TimeUnit.SECONDS),
					withdrawalFuture.get(30, TimeUnit.SECONDS));
			assertThat(statuses).containsExactlyInAnyOrder(201, 409);
		}
		finally {
			pool.shutdownNow();
		}

		Map<String, Object> account = get("/api/v1/accounts/" + accountId).getBody();
		BigDecimal balance = money(account, "balance");
		BigDecimal held = money(account, "heldAmount");
		BigDecimal available = money(account, "availableBalance");
		assertThat(available).isEqualByComparingTo(balance.subtract(held));
		assertThat(available).isGreaterThanOrEqualTo(BigDecimal.ZERO);
		assertThat(available).isEqualByComparingTo("300.00");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	private Map<String, Object> createCustomer() {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/customers",
				Map.of("firstName", "Asha", "lastName", "Rao",
						"email", "lifecycle." + UUID.randomUUID() + "@example.com"));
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
		RestClient.RequestBodySpec spec = this.client.post()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON);
		if (body != null) {
			return spec.body(body).retrieve().toEntity(JSON);
		}
		return spec.retrieve().toEntity(JSON);
	}

	private List<Map<String, Object>> journal() {
		List<Map<String, Object>> entries = getList("/api/v1/journal-entries?limit=200").getBody();
		assertThat(entries).isNotNull();
		return entries;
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
