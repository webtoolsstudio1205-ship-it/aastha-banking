package com.aastha.banking;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;

import com.aastha.banking.interest.InterestAccrualScheduler;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * End-to-end coverage for fee postings (GL 4000), savings interest-rate setup,
 * daily interest accrual postings (GL 5000), per-date idempotency, future-date
 * rejection, the scheduled run and audit rows.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FeesAndInterestIntegrationTests {

	private static final ParameterizedTypeReference<Map<String, Object>> JSON = new ParameterizedTypeReference<>() {
	};

	private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST = new ParameterizedTypeReference<>() {
	};

	@Value("${local.server.port}")
	private int port;

	@Autowired
	private InterestAccrualScheduler scheduler;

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
	void feeChargesAvailableBalanceCreditsIncomeAndIsAudited() {
		Map<String, Object> account = openAccount(createCustomer().get("id").toString(), "CHECKING");
		String accountId = account.get("id").toString();
		String glCode = account.get("accountNumber").toString();
		assertThat(post("/api/v1/accounts/" + accountId + "/deposits", Map.of("amount", 500))
			.getStatusCode().value()).isEqualTo(201);

		ResponseEntity<Map<String, Object>> fee = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 25.50, "description", "Monthly maintenance fee"));
		assertThat(fee.getStatusCode().value()).as("fee: %s", fee.getBody()).isEqualTo(201);
		assertThat(fee.getBody()).containsEntry("kind", "FEE")
			.containsEntry("description", "Monthly maintenance fee");
		assertThat(fee.getBody().get("reference").toString()).startsWith("FEE-");
		String feeId = fee.getBody().get("id").toString();
		List<Map<String, Object>> lines = lines(fee.getBody());
		assertThat(lines).hasSize(2);
		assertThat(line(lines, glCode)).containsEntry("direction", "DEBIT");
		assertThat(new BigDecimal(line(lines, glCode).get("amount").toString())).isEqualByComparingTo("25.50");
		assertThat(line(lines, "4000")).containsEntry("direction", "CREDIT");
		assertThat(new BigDecimal(line(lines, "4000").get("amount").toString())).isEqualByComparingTo("25.50");

		Map<String, Object> updated = get("/api/v1/accounts/" + accountId).getBody();
		assertThat(money(updated, "balance")).isEqualByComparingTo("474.50");
		assertThat(money(updated, "availableBalance")).isEqualByComparingTo("474.50");

		ResponseEntity<Map<String, Object>> tooLarge = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 474.51));
		assertThat(tooLarge.getStatusCode().value()).isEqualTo(409);
		assertThat(tooLarge.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");

		// Holds reduce available balance, so a fee cannot spend reserved funds.
		ResponseEntity<Map<String, Object>> hold = post("/api/v1/accounts/" + accountId + "/holds",
				Map.of("amount", 400, "reason", "Fee hold test"));
		assertThat(hold.getStatusCode().value()).isEqualTo(201);
		ResponseEntity<Map<String, Object>> heldFee = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 100));
		assertThat(heldFee.getStatusCode().value()).isEqualTo(409);
		assertThat(heldFee.getBody()).containsEntry("code", "INSUFFICIENT_FUNDS");
		assertThat(post("/api/v1/holds/" + hold.getBody().get("id") + "/release", Map.of("reason", "Done"))
			.getStatusCode().value()).isEqualTo(200);

		ResponseEntity<Map<String, Object>> negative = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", -5));
		assertThat(negative.getStatusCode().value()).isEqualTo(400);
		assertThat(negative.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> unknown = post("/api/v1/accounts/" + UUID.randomUUID() + "/fees",
				Map.of("amount", 5));
		assertThat(unknown.getStatusCode().value()).isEqualTo(404);

		assertThat(post("/api/v1/accounts/" + accountId + "/freeze", Map.of("reason", "Review"))
			.getStatusCode().value()).isEqualTo(200);
		ResponseEntity<Map<String, Object>> frozenFee = post("/api/v1/accounts/" + accountId + "/fees",
				Map.of("amount", 5));
		assertThat(frozenFee.getStatusCode().value()).isEqualTo(409);
		assertThat(frozenFee.getBody()).containsEntry("code", "ACCOUNT_NOT_ACTIVE");

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> audit = findAudit(logs, "FEE", feeId);
		assertThat(audit).containsEntry("actorUsername", "admin")
			.containsEntry("entityType", "JOURNAL_ENTRY")
			.containsEntry("currency", "INR");
		assertThat(new BigDecimal(audit.get("amount").toString())).isEqualByComparingTo("25.50");
		assertThat(audit.get("detail").toString()).contains("Monthly maintenance fee");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void interestRateAppliesOnlyToSavingsAndValidatesRange() {
		String checkingId = openAccount(createCustomer().get("id").toString(), "CHECKING").get("id").toString();
		Map<String, Object> savings = openAccount(createCustomer().get("id").toString(), "SAVINGS");
		String savingsId = savings.get("id").toString();

		assertThat(new BigDecimal(savings.get("interestRate").toString())).isEqualByComparingTo("0.0000");

		ResponseEntity<Map<String, Object>> checkingRate = patch("/api/v1/accounts/" + checkingId + "/interest-rate",
				Map.of("annualRatePercent", 3.5));
		assertThat(checkingRate.getStatusCode().value()).isEqualTo(409);
		assertThat(checkingRate.getBody()).containsEntry("code", "INTEREST_NOT_APPLICABLE");

		ResponseEntity<Map<String, Object>> setRate = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 3.65));
		assertThat(setRate.getStatusCode().value()).as("rate: %s", setRate.getBody()).isEqualTo(200);
		assertThat(new BigDecimal(setRate.getBody().get("interestRate").toString())).isEqualByComparingTo("3.6500");

		ResponseEntity<Map<String, Object>> zeroRate = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 0));
		assertThat(zeroRate.getStatusCode().value()).isEqualTo(200);
		assertThat(new BigDecimal(zeroRate.getBody().get("interestRate").toString())).isEqualByComparingTo("0");

		ResponseEntity<Map<String, Object>> overLimit = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 100.0001));
		assertThat(overLimit.getStatusCode().value()).isEqualTo(400);
		assertThat(overLimit.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> negativeRate = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", -1));
		assertThat(negativeRate.getStatusCode().value()).isEqualTo(400);
		assertThat(negativeRate.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> tooPrecise = patch("/api/v1/accounts/" + savingsId + "/interest-rate",
				Map.of("annualRatePercent", 3.12345));
		assertThat(tooPrecise.getStatusCode().value()).isEqualTo(400);
		assertThat(tooPrecise.getBody()).containsEntry("code", "VALIDATION_FAILED");
		ResponseEntity<Map<String, Object>> missing = patch(
				"/api/v1/accounts/" + UUID.randomUUID() + "/interest-rate", Map.of("annualRatePercent", 3.5));
		assertThat(missing.getStatusCode().value()).isEqualTo(404);

		assertThat(patch("/api/v1/accounts/" + savingsId + "/interest-rate", Map.of("annualRatePercent", 3.65))
			.getStatusCode().value()).isEqualTo(200);
		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> audit = logs.stream()
			.filter((row) -> "INTEREST_RATE_CHANGED".equals(row.get("action")) && savingsId.equals(row.get("entityId")))
			.findFirst()
			.orElseThrow();
		assertThat(audit).containsEntry("actorUsername", "admin")
			.containsEntry("entityType", "ACCOUNT")
			.containsEntry("currency", "INR");
		assertThat(audit.get("detail").toString()).contains("3.6500% p.a.");
	}

	@Test
	void dailyAccrualPostsBalancedInterestOncePerAccountAndDate() {
		Map<String, Object> savings = openAccount(createCustomer().get("id").toString(), "SAVINGS");
		String savingsId = savings.get("id").toString();
		String glCode = savings.get("accountNumber").toString();
		assertThat(patch("/api/v1/accounts/" + savingsId + "/interest-rate", Map.of("annualRatePercent", 3.65))
			.getStatusCode().value()).isEqualTo(200);
		assertThat(post("/api/v1/accounts/" + savingsId + "/deposits", Map.of("amount", 10000))
			.getStatusCode().value()).isEqualTo(201);

		// Accounts that must not accrue: checking, zero-rate savings and frozen savings.
		String checkingId = openAccount(createCustomer().get("id").toString(), "CHECKING").get("id").toString();
		assertThat(post("/api/v1/accounts/" + checkingId + "/deposits", Map.of("amount", 5000))
			.getStatusCode().value()).isEqualTo(201);
		Map<String, Object> zeroRate = openAccount(createCustomer().get("id").toString(), "SAVINGS");
		assertThat(post("/api/v1/accounts/" + zeroRate.get("id") + "/deposits", Map.of("amount", 5000))
			.getStatusCode().value()).isEqualTo(201);
		Map<String, Object> frozen = openAccount(createCustomer().get("id").toString(), "SAVINGS");
		String frozenId = frozen.get("id").toString();
		assertThat(patch("/api/v1/accounts/" + frozenId + "/interest-rate", Map.of("annualRatePercent", 3.65))
			.getStatusCode().value()).isEqualTo(200);
		assertThat(post("/api/v1/accounts/" + frozenId + "/deposits", Map.of("amount", 2000))
			.getStatusCode().value()).isEqualTo(201);
		assertThat(post("/api/v1/accounts/" + frozenId + "/freeze", Map.of("reason", "No accrual while frozen"))
			.getStatusCode().value()).isEqualTo(200);

		LocalDate day = LocalDate.now(ZoneOffset.UTC).minusDays(1);

		ResponseEntity<Map<String, Object>> first = post("/api/v1/interest/accruals", Map.of("date", day.toString()));
		assertThat(first.getStatusCode().value()).as("accrual: %s", first.getBody()).isEqualTo(200);
		assertThat(first.getBody()).containsEntry("accrualDate", day.toString());
		Map<String, Object> accrual = findAccrual(first.getBody(), savingsId);
		assertThat(accrual.get("entryReference").toString()).startsWith("INT-");
		assertThat(money(accrual, "amount")).isEqualByComparingTo("1.00");
		assertThat(money(accrual, "balanceBasis")).isEqualByComparingTo("10000.00");
		assertThat(new BigDecimal(accrual.get("annualRate").toString())).isEqualByComparingTo("3.6500");
		assertThat(accrual.get("accrualDate")).isEqualTo(day.toString());
		assertThat(findAccrual(first.getBody(), checkingId)).isNull();
		assertThat(findAccrual(first.getBody(), zeroRate.get("id").toString())).isNull();
		assertThat(findAccrual(first.getBody(), frozenId)).isNull();
		int evaluated = ((Number) first.getBody().get("accountsEvaluated")).intValue();
		int accrued = ((Number) first.getBody().get("accountsAccrued")).intValue();
		int skipped = ((Number) first.getBody().get("accountsSkipped")).intValue();
		assertThat(accrued + skipped).isEqualTo(evaluated);
		assertThat(accrued).isGreaterThanOrEqualTo(1);
		assertThat(money(first.getBody(), "totalAccrued")).isGreaterThanOrEqualTo(new BigDecimal("1.00"));

		Map<String, Object> updated = get("/api/v1/accounts/" + savingsId).getBody();
		assertThat(money(updated, "balance")).isEqualByComparingTo("10001.00");
		assertThat(money(updated, "availableBalance")).isEqualByComparingTo("10001.00");

		String entryId = accrual.get("entryId").toString();
		Map<String, Object> entry = get("/api/v1/journal-entries/" + entryId).getBody();
		assertThat(entry).containsEntry("kind", "INTEREST_ACCRUAL");
		List<Map<String, Object>> lines = lines(entry);
		assertThat(line(lines, "5000")).containsEntry("direction", "DEBIT");
		assertThat(new BigDecimal(line(lines, "5000").get("amount").toString())).isEqualByComparingTo("1.00");
		assertThat(line(lines, glCode)).containsEntry("direction", "CREDIT");
		assertThat(new BigDecimal(line(lines, glCode).get("amount").toString())).isEqualByComparingTo("1.00");

		// Running the same UTC date again is a no-op for this account.
		ResponseEntity<Map<String, Object>> replay = post("/api/v1/interest/accruals",
				Map.of("date", day.toString()));
		assertThat(replay.getStatusCode().value()).isEqualTo(200);
		assertThat(findAccrual(replay.getBody(), savingsId)).isNull();
		assertThat(money(get("/api/v1/accounts/" + savingsId).getBody(), "balance")).isEqualByComparingTo("10001.00");
		List<Map<String, Object>> accountAccruals = getList(
				"/api/v1/interest/accruals?accountId=" + savingsId + "&limit=200").getBody();
		assertThat(accountAccruals).isNotNull();
		assertThat(accountAccruals.stream().filter((row) -> day.toString().equals(row.get("accrualDate"))).count())
			.isEqualTo(1);

		// The next day accrues on the updated balance (10001 * 3.65 / 36500 = 1.0001 -> 1.00).
		LocalDate nextDay = day.plusDays(1);
		ResponseEntity<Map<String, Object>> second = post("/api/v1/interest/accruals",
				Map.of("date", nextDay.toString()));
		assertThat(second.getStatusCode().value()).isEqualTo(200);
		Map<String, Object> secondAccrual = findAccrual(second.getBody(), savingsId);
		assertThat(secondAccrual).isNotNull();
		assertThat(money(secondAccrual, "amount")).isEqualByComparingTo("1.00");
		assertThat(money(secondAccrual, "balanceBasis")).isEqualByComparingTo("10001.00");
		assertThat(money(get("/api/v1/accounts/" + savingsId).getBody(), "balance")).isEqualByComparingTo("10002.00");

		ResponseEntity<Map<String, Object>> future = post("/api/v1/interest/accruals",
				Map.of("date", LocalDate.now(ZoneOffset.UTC).plusDays(1).toString()));
		assertThat(future.getStatusCode().value()).isEqualTo(400);
		assertThat(future.getBody()).containsEntry("code", "FUTURE_ACCRUAL_DATE");
		assertThat(get("/api/v1/interest/accruals?accountId=" + UUID.randomUUID()).getStatusCode().value())
			.isEqualTo(404);

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> audit = findAudit(logs, "INTEREST_ACCRUAL", entryId);
		assertThat(audit).containsEntry("actorUsername", "admin")
			.containsEntry("entityType", "JOURNAL_ENTRY")
			.containsEntry("currency", "INR");
		assertThat(new BigDecimal(audit.get("amount").toString())).isEqualByComparingTo("1.00");
		assertThat(audit.get("detail").toString()).contains(day.toString());
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	@Test
	void schedulerAccruesTodaysInterestAsSystemActor() {
		Map<String, Object> savings = openAccount(createCustomer().get("id").toString(), "SAVINGS");
		String savingsId = savings.get("id").toString();
		assertThat(patch("/api/v1/accounts/" + savingsId + "/interest-rate", Map.of("annualRatePercent", 3.65))
			.getStatusCode().value()).isEqualTo(200);
		assertThat(post("/api/v1/accounts/" + savingsId + "/deposits", Map.of("amount", 10000))
			.getStatusCode().value()).isEqualTo(201);

		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		this.scheduler.runDailyAccrual();

		List<Map<String, Object>> accountAccruals = getList(
				"/api/v1/interest/accruals?accountId=" + savingsId + "&limit=200").getBody();
		assertThat(accountAccruals).isNotNull();
		Map<String, Object> todays = accountAccruals.stream()
			.filter((row) -> today.toString().equals(row.get("accrualDate")))
			.findFirst()
			.orElseThrow(() -> new AssertionError("Scheduler did not accrue interest for " + savingsId + " on " + today));
		assertThat(money(todays, "amount")).isEqualByComparingTo("1.00");
		String entryId = todays.get("entryId").toString();

		List<Map<String, Object>> logs = getList("/api/v1/audit-logs?limit=500").getBody();
		assertThat(logs).isNotNull();
		Map<String, Object> audit = findAudit(logs, "INTEREST_ACCRUAL", entryId);
		assertThat(audit).containsEntry("actorUsername", "system")
			.containsEntry("entityType", "JOURNAL_ENTRY");
		assertThat(new BigDecimal(audit.get("amount").toString())).isEqualByComparingTo("1.00");

		// A second scheduled run on the same day does not double accrue.
		this.scheduler.runDailyAccrual();
		long countForToday = getList("/api/v1/interest/accruals?accountId=" + savingsId + "&limit=200").getBody()
			.stream()
			.filter((row) -> today.toString().equals(row.get("accrualDate")))
			.count();
		assertThat(countForToday).isEqualTo(1);
		assertThat(money(get("/api/v1/accounts/" + savingsId).getBody(), "balance")).isEqualByComparingTo("10001.00");
		assertThat(get("/api/v1/reports/trial-balance").getBody()).containsEntry("balanced", true);
	}

	private Map<String, Object> findAccrual(Map<String, Object> result, String accountId) {
		@SuppressWarnings("unchecked")
		List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("accruals");
		return rows.stream()
			.filter((row) -> accountId.equals(row.get("accountId")))
			.findFirst()
			.orElse(null);
	}

	private Map<String, Object> createCustomer() {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/customers",
				Map.of("firstName", "Asha", "lastName", "Rao",
						"email", "fees." + UUID.randomUUID() + "@example.com"));
		assertThat(response.getStatusCode().value()).isEqualTo(201);
		return response.getBody();
	}

	private Map<String, Object> openAccount(String customerId, String type) {
		ResponseEntity<Map<String, Object>> response = post("/api/v1/accounts",
				Map.of("customerId", customerId, "type", type, "currency", "INR"));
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
		return this.client.post()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.toEntity(JSON);
	}

	private ResponseEntity<Map<String, Object>> patch(String path, Object body) {
		return this.client.patch()
			.uri(path)
			.header(HttpHeaders.COOKIE, this.adminCookie)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON)
			.body(body)
			.retrieve()
			.toEntity(JSON);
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
