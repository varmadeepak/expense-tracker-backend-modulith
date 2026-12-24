package com.expensetracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * API tests for budgets (M5, ADR 006). The first half covers storing budgets (set, change, delete, ownership,
 * validation). The "spent vs limit" tests (GET) at the bottom are the part you write; one reference test is there.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class BudgetApiTests {

	static final String OVERALL = "/api/budgets/overall";
	static final String CATEGORY_BUDGETS = "/api/budgets/categories";
	static final String USER_HEADER = "X-Dev-User";

	@Autowired
	MockMvc mockMvc;

	// ---------------------------------------------------------------------------------------------
	// helpers
	// ---------------------------------------------------------------------------------------------

	static String newUser() {
		return UUID.randomUUID().toString();
	}

	static String budgetJson(String currency, String limit) {
		return "{\"currency\": \"%s\", \"limitAmount\": \"%s\"}".formatted(currency, limit);
	}

	ResultActions setOverall(String user, String currency, String limit) throws Exception {
		return mockMvc.perform(put(OVERALL).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(budgetJson(currency, limit)));
	}

	ResultActions deleteOverall(String user, String currency) throws Exception {
		return mockMvc.perform(delete(OVERALL).header(USER_HEADER, user).param("currency", currency));
	}

	ResultActions setForCategory(String user, String categoryId, String currency, String limit) throws Exception {
		return mockMvc.perform(put(CATEGORY_BUDGETS + "/{id}", categoryId).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(budgetJson(currency, limit)));
	}

	ResultActions deleteForCategory(String user, String categoryId, String currency) throws Exception {
		return mockMvc.perform(delete(CATEGORY_BUDGETS + "/{id}", categoryId).header(USER_HEADER, user)
				.param("currency", currency));
	}

	static String idOf(ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

	String category(String user, String name) throws Exception {
		String body = mockMvc.perform(post("/api/categories").header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"" + name + "\"}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	void confirmedTransaction(String user, String amount, String currency, String occurredAt, String categoryId)
			throws Exception {
		String json = """
				{"amount": "%s", "currency": "%s", "occurredAt": "%s", "merchant": "Shop", "paymentMethod": "UPI"%s}
				""".formatted(amount, currency, occurredAt,
				categoryId == null ? "" : ", \"categoryId\": \"" + categoryId + "\"");
		String body = mockMvc.perform(post("/api/transactions").header(USER_HEADER, user)
				.header("Idempotency-Key", UUID.randomUUID().toString())
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(body, "$.id");
		mockMvc.perform(put("/api/transactions/{id}/status", id).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"CONFIRMED\"}"))
				.andExpect(status().isOk());
	}

	// ---------------------------------------------------------------------------------------------
	// overall budget: storing
	// ---------------------------------------------------------------------------------------------

	@Test
	void settingAgainChangesTheLimitAndKeepsTheId() throws Exception {
		String user = newUser();

		ResultActions first = setOverall(user, "INR", "30000").andExpect(status().isOk())
				.andExpect(jsonPath("$.categoryId").doesNotExist())
				.andExpect(jsonPath("$.currency").value("INR"));
		String id = idOf(first);

		ResultActions second = setOverall(user, "INR", "45000.50").andExpect(status().isOk());

		assertThat(idOf(second)).isEqualTo(id);
		BigDecimal limit = new BigDecimal(JsonPath.read(second.andReturn().getResponse().getContentAsString(),
				"$.limitAmount").toString());
		assertThat(limit).isEqualByComparingTo("45000.50");
	}

	@Test
	void eachCurrencyHasItsOwnBudget() throws Exception {
		String user = newUser();

		String inr = idOf(setOverall(user, "INR", "30000"));
		String usd = idOf(setOverall(user, "USD", "400"));

		assertThat(inr).isNotEqualTo(usd);
	}

	@Test
	void invalidLimitsAndCurrenciesAreRejected() throws Exception {
		String user = newUser();

		setOverall(user, "INR", "0").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		setOverall(user, "INR", "-5").andExpect(status().isBadRequest());
		setOverall(user, "INR", "10.12345").andExpect(status().isBadRequest()); // more than 4 decimals
		setOverall(user, "inr", "100").andExpect(status().isBadRequest());
		setOverall(user, "RUPEE", "100").andExpect(status().isBadRequest());
		mockMvc.perform(put(OVERALL).header(USER_HEADER, user).contentType(MediaType.APPLICATION_JSON)
				.content("{\"limitAmount\": \"100\"}")).andExpect(status().isBadRequest()); // no currency
	}

	@Test
	void deleteRemovesTheBudgetAndASecondDeleteIsA404() throws Exception {
		String user = newUser();
		String id = idOf(setOverall(user, "INR", "100"));

		deleteOverall(user, "INR").andExpect(status().isNoContent());
		deleteOverall(user, "INR").andExpect(status().isNotFound());

		// setting again creates a fresh budget
		assertThat(idOf(setOverall(user, "INR", "100"))).isNotEqualTo(id);
	}

	@Test
	void aUserCannotTouchAnotherUsersBudget() throws Exception {
		String owner = newUser();
		String other = newUser();
		String id = idOf(setOverall(owner, "INR", "100"));

		deleteOverall(other, "INR").andExpect(status().isNotFound());

		// the other user's own PUT makes their own budget, and the owner's is untouched
		assertThat(idOf(setOverall(other, "INR", "999"))).isNotEqualTo(id);
		assertThat(idOf(setOverall(owner, "INR", "100"))).isEqualTo(id);
	}

	@Test
	void parallelFirstSetsNeverFailWithAServerError() throws Exception {
		String user = newUser();
		int n = 10;
		ExecutorService pool = Executors.newFixedThreadPool(n);
		CountDownLatch go = new CountDownLatch(1);
		List<Future<Integer>> results = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			results.add(pool.submit(() -> {
				go.await();
				return setOverall(user, "INR", "100").andReturn().getResponse().getStatus();
			}));
		}
		go.countDown();
		List<Integer> codes = new ArrayList<>();
		for (Future<Integer> f : results) {
			codes.add(f.get());
		}
		pool.shutdown();

		assertThat(codes).allMatch(code -> code == 200 || code == 409);
		assertThat(codes).contains(200);
		setOverall(user, "INR", "100").andExpect(status().isOk()); // exactly one row exists: this updates it
	}

	// ---------------------------------------------------------------------------------------------
	// category budget: storing
	// ---------------------------------------------------------------------------------------------

	@Test
	void categoryBudgetIsCreatedChangedAndDeleted() throws Exception {
		String user = newUser();
		String food = category(user, "Food");

		ResultActions first = setForCategory(user, food, "INR", "5000").andExpect(status().isOk())
				.andExpect(jsonPath("$.categoryId").value(food));
		String id = idOf(first);

		assertThat(idOf(setForCategory(user, food, "INR", "6000"))).isEqualTo(id);
		assertThat(idOf(setForCategory(user, food, "USD", "60"))).isNotEqualTo(id); // other currency

		deleteForCategory(user, food, "INR").andExpect(status().isNoContent());
		deleteForCategory(user, food, "INR").andExpect(status().isNotFound());
		deleteForCategory(user, food, "EUR").andExpect(status().isNotFound());
	}

	@Test
	void categoryMustBeTheCallersLiveCategory() throws Exception {
		String owner = newUser();
		String other = newUser();
		String food = category(owner, "Food");

		setForCategory(other, food, "INR", "100").andExpect(status().isNotFound()); // someone else's
		setForCategory(owner, UUID.randomUUID().toString(), "INR", "100").andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/categories/{id}", food).header(USER_HEADER, owner))
				.andExpect(status().isNoContent());
		setForCategory(owner, food, "INR", "100").andExpect(status().isNotFound()); // deleted
	}

	@Test
	void sameCategoryBudgetsOfDifferentUsersAreSeparate() throws Exception {
		String a = newUser();
		String b = newUser();

		String budgetA = idOf(setForCategory(a, category(a, "Food"), "INR", "100"));
		String budgetB = idOf(setForCategory(b, category(b, "Food"), "INR", "100"));

		assertThat(budgetA).isNotEqualTo(budgetB);
	}

	@Test
	void overallAndCategoryBudgetsAreIndependent() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		String overall = idOf(setOverall(user, "INR", "30000"));
		String forFood = idOf(setForCategory(user, food, "INR", "5000"));
		assertThat(overall).isNotEqualTo(forFood);

		deleteForCategory(user, food, "INR").andExpect(status().isNoContent());

		assertThat(idOf(setOverall(user, "INR", "30000"))).isEqualTo(overall); // still there
	}

	// ---------------------------------------------------------------------------------------------
	// "spent vs limit": the part you write. One reference test, then the ones from the assignment.
	// ---------------------------------------------------------------------------------------------

	@Test
	void overallStatusShowsSpentRemainingAndPercent() throws Exception {
		String user = newUser();
		setOverall(user, "INR", "1000").andExpect(status().isOk());
		confirmedTransaction(user, "200", "INR", "2026-12-05T10:00:00Z", null);
		confirmedTransaction(user, "300", "INR", "2026-12-10T10:00:00Z", null);

		String json = mockMvc.perform(get(OVERALL).header(USER_HEADER, user)
				.param("month", "2026-12").param("zone", "UTC"))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

		assertThat((List<?>) JsonPath.read(json, "$.budgets")).hasSize(1);
		assertThat(decimal(json, "$.budgets[0].limitAmount")).isEqualByComparingTo("1000");
		assertThat(decimal(json, "$.budgets[0].spent")).isEqualByComparingTo("500");
		assertThat(decimal(json, "$.budgets[0].remaining")).isEqualByComparingTo("500");
		assertThat(decimal(json, "$.budgets[0].percentUsed")).isEqualByComparingTo("50.0");
		assertThat((Boolean) JsonPath.read(json, "$.budgets[0].overLimit")).isFalse();
	}

	/** Creates a transaction and moves it to the given status (null leaves it PENDING). */
	void transactionWithStatus(String user, String amount, String currency, String occurredAt, String categoryId,
			String finalStatus) throws Exception {
		String json = """
				{"amount": "%s", "currency": "%s", "occurredAt": "%s", "merchant": "Shop", "paymentMethod": "UPI"%s}
				""".formatted(amount, currency, occurredAt,
				categoryId == null ? "" : ", \"categoryId\": \"" + categoryId + "\"");
		String body = mockMvc.perform(post("/api/transactions").header(USER_HEADER, user)
				.header("Idempotency-Key", UUID.randomUUID().toString())
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		if (finalStatus != null) {
			String id = JsonPath.read(body, "$.id");
			mockMvc.perform(put("/api/transactions/{id}/status", id).header(USER_HEADER, user)
					.contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + finalStatus + "\"}"))
					.andExpect(status().isOk());
		}
	}

	String overallStatus(String user, String month, String zone) throws Exception {
		return mockMvc.perform(get(OVERALL).header(USER_HEADER, user).param("month", month).param("zone", zone))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	String categoryStatus(String user, String month, String zone) throws Exception {
		return mockMvc.perform(get(CATEGORY_BUDGETS).header(USER_HEADER, user).param("month", month).param("zone", zone))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	/** The assignment's dataset. Budgets: overall INR 1000, overall USD 15, Food INR 500. */
	record Dataset(String user, String food) {
	}

	Dataset dataset() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		transactionWithStatus(user, "200", "INR", "2026-12-05T10:00:00Z", food, "CONFIRMED"); // 1
		transactionWithStatus(user, "300", "INR", "2026-12-10T10:00:00Z", food, "CONFIRMED"); // 2
		transactionWithStatus(user, "100", "INR", "2026-12-12T10:00:00Z", food, "REVERSED"); // 3: never counts
		transactionWithStatus(user, "150", "INR", "2026-12-12T10:00:00Z", food, null); // 4: pending, never counts
		transactionWithStatus(user, "70", "INR", "2026-12-31T18:30:00Z", food, "CONFIRMED"); // 5: 1 Jan in Kolkata
		transactionWithStatus(user, "40", "INR", "2026-11-30T18:30:00Z", food, "CONFIRMED"); // 6: 1 Dec in Kolkata
		transactionWithStatus(user, "20", "USD", "2026-12-15T10:00:00Z", food, "CONFIRMED"); // 7
		transactionWithStatus(user, "25", "INR", "2026-12-10T10:00:00Z", null, "CONFIRMED"); // 8: no category
		setOverall(user, "INR", "1000").andExpect(status().isOk());
		setOverall(user, "USD", "15").andExpect(status().isOk());
		setForCategory(user, food, "INR", "500").andExpect(status().isOk());
		return new Dataset(user, food);
	}

	static void assertStatus(String json, String path, String limit, String spent, String remaining, String percent,
			boolean overLimit) {
		assertThat(decimal(json, path + ".limitAmount")).as("limit").isEqualByComparingTo(limit);
		assertThat(decimal(json, path + ".spent")).as("spent").isEqualByComparingTo(spent);
		assertThat(decimal(json, path + ".remaining")).as("remaining").isEqualByComparingTo(remaining);
		assertThat(decimal(json, path + ".percentUsed")).as("percentUsed").isEqualByComparingTo(percent);
		assertThat((Boolean) JsonPath.read(json, path + ".overLimit")).as("overLimit").isEqualTo(overLimit);
	}

	@Test
	void overallInKolkataAndUtcDiffer() throws Exception {
		Dataset d = dataset();

		String kolkata = overallStatus(d.user(), "2026-12", "Asia/Kolkata");
		// INR budgets come first (ordered by currency): 200 + 300 + 40 + 25 = 565
		assertStatus(kolkata, "$.budgets[0]", "1000", "565", "435", "56.5", false);
		// USD: 20 against 15
		assertStatus(kolkata, "$.budgets[1]", "15", "20", "-5", "133.3", true);

		String utc = overallStatus(d.user(), "2026-12", "UTC");
		assertStatus(utc, "$.budgets[0]", "1000", "595", "405", "59.5", false); // 200 + 300 + 70 + 25
	}

	@Test
	void categoryBudgetCountsOnlyItsCategory() throws Exception {
		Dataset d = dataset();

		String kolkata = categoryStatus(d.user(), "2026-12", "Asia/Kolkata");
		assertThat((List<?>) JsonPath.read(kolkata, "$.budgets")).hasSize(1);
		assertThat((String) JsonPath.read(kolkata, "$.budgets[0].categoryName")).isEqualTo("Food");
		assertThat((String) JsonPath.read(kolkata, "$.budgets[0].categoryId")).isEqualTo(d.food());
		// 200 + 300 + 40 = 540 (the 25 with no category and the 20 USD are not Food INR)
		assertStatus(kolkata, "$.budgets[0]", "500", "540", "-40", "108.0", true);

		String utc = categoryStatus(d.user(), "2026-12", "UTC");
		assertStatus(utc, "$.budgets[0]", "500", "570", "-70", "114.0", true); // 200 + 300 + 70
	}

	@Test
	void spendingExactlyAtTheLimitIsNotOver() throws Exception {
		String user = newUser();
		setOverall(user, "INR", "100").andExpect(status().isOk());
		transactionWithStatus(user, "100", "INR", "2026-12-10T10:00:00Z", null, "CONFIRMED");

		assertStatus(overallStatus(user, "2026-12", "UTC"), "$.budgets[0]", "100", "100", "0", "100.0", false);

		transactionWithStatus(user, "1", "INR", "2026-12-11T10:00:00Z", null, "CONFIRMED");
		assertStatus(overallStatus(user, "2026-12", "UTC"), "$.budgets[0]", "100", "101", "-1", "101.0", true);
	}

	@Test
	void aBudgetWithNoSpendingShowsZeroSpent() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		setOverall(user, "INR", "1000").andExpect(status().isOk());
		setForCategory(user, food, "INR", "500").andExpect(status().isOk());

		assertStatus(overallStatus(user, "2026-12", "UTC"), "$.budgets[0]", "1000", "0", "1000", "0.0", false);
		assertStatus(categoryStatus(user, "2026-12", "UTC"), "$.budgets[0]", "500", "0", "500", "0.0", false);
	}

	@Test
	void spendingInAnotherCurrencyIsIgnored() throws Exception {
		String user = newUser();
		setOverall(user, "INR", "1000").andExpect(status().isOk());
		transactionWithStatus(user, "50", "USD", "2026-12-10T10:00:00Z", null, "CONFIRMED"); // no USD budget

		String json = overallStatus(user, "2026-12", "UTC");

		assertThat((List<?>) JsonPath.read(json, "$.budgets")).hasSize(1); // no entry for USD
		assertStatus(json, "$.budgets[0]", "1000", "0", "1000", "0.0", false);
	}

	@Test
	void noBudgetsGivesAnEmptyList() throws Exception {
		String user = newUser();
		transactionWithStatus(user, "50", "INR", "2026-12-10T10:00:00Z", null, "CONFIRMED");

		assertThat((List<?>) JsonPath.read(overallStatus(user, "2026-12", "UTC"), "$.budgets")).isEmpty();
		assertThat((List<?>) JsonPath.read(categoryStatus(user, "2026-12", "UTC"), "$.budgets")).isEmpty();
	}

	@Test
	void aDeletedCategorysBudgetIsLeftOut() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		String travel = category(user, "Travel");
		setForCategory(user, food, "INR", "500").andExpect(status().isOk());
		setForCategory(user, travel, "INR", "800").andExpect(status().isOk());
		mockMvc.perform(delete("/api/categories/{id}", food).header(USER_HEADER, user))
				.andExpect(status().isNoContent());

		String json = categoryStatus(user, "2026-12", "UTC");

		assertThat((List<String>) JsonPath.read(json, "$.budgets[*].categoryName")).containsExactly("Travel");
	}

	@Test
	void categoryBudgetsAreOrderedByNameThenCurrency() throws Exception {
		String user = newUser();
		String travel = category(user, "Travel");
		String food = category(user, "Food");
		setForCategory(user, travel, "INR", "1").andExpect(status().isOk());
		setForCategory(user, food, "USD", "1").andExpect(status().isOk());
		setForCategory(user, food, "INR", "1").andExpect(status().isOk());

		String json = categoryStatus(user, "2026-12", "UTC");

		assertThat((List<String>) JsonPath.read(json, "$.budgets[*].categoryName"))
			.containsExactly("Food", "Food", "Travel");
		assertThat((List<String>) JsonPath.read(json, "$.budgets[*].currency")).containsExactly("INR", "USD", "INR");
	}

	@Test
	void changingTheLimitChangesRemainingAndPercent() throws Exception {
		String user = newUser();
		setOverall(user, "INR", "1000").andExpect(status().isOk());
		transactionWithStatus(user, "250", "INR", "2026-12-10T10:00:00Z", null, "CONFIRMED");
		assertStatus(overallStatus(user, "2026-12", "UTC"), "$.budgets[0]", "1000", "250", "750", "25.0", false);

		setOverall(user, "INR", "500").andExpect(status().isOk());

		assertStatus(overallStatus(user, "2026-12", "UTC"), "$.budgets[0]", "500", "250", "250", "50.0", false);
	}

	@Test
	void statusReportsAreScopedToTheUser() throws Exception {
		Dataset d = dataset();
		String other = newUser();

		assertThat((List<?>) JsonPath.read(overallStatus(other, "2026-12", "UTC"), "$.budgets")).isEmpty();
		assertThat((List<?>) JsonPath.read(categoryStatus(other, "2026-12", "UTC"), "$.budgets")).isEmpty();
		assertThat((List<?>) JsonPath.read(overallStatus(d.user(), "2026-12", "UTC"), "$.budgets")).hasSize(2);
	}

	@Test
	void badMonthOrZoneIsA400() throws Exception {
		String user = newUser();
		for (String url : List.of(OVERALL, CATEGORY_BUDGETS)) {
			mockMvc.perform(get(url).header(USER_HEADER, user).param("month", "2026-13"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
			mockMvc.perform(get(url).header(USER_HEADER, user).param("month", "2026-12").param("zone", "Mars/Base"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
			mockMvc.perform(get(url).header(USER_HEADER, user)).andExpect(status().isBadRequest()); // month missing
		}
	}

	static BigDecimal decimal(String json, String path) {
		return new BigDecimal(JsonPath.read(json, path).toString());
	}

}
