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
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
 * API tests for reports (M4), built on the fixed dataset from docs/assignment/05-m4-reporting.md.
 * Every expected number was calculated by hand from that table, not from the code.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class ReportApiTests {

	static final String REPORTS = "/api/reports";
	static final String USER_HEADER = "X-Dev-User";

	@Autowired
	MockMvc mockMvc;

	// ---------------------------------------------------------------------------------------------
	// helpers
	// ---------------------------------------------------------------------------------------------

	static String newUser() {
		return UUID.randomUUID().toString();
	}

	String category(String user, String name) throws Exception {
		String body = mockMvc.perform(post("/api/categories").header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"" + name + "\"}"))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	/** Creates a transaction (PENDING) and returns its id. categoryId may be null. */
	String transaction(String user, String amount, String currency, String occurredAt, String categoryId)
			throws Exception {
		String json = """
				{"amount": "%s", "currency": "%s", "occurredAt": "%s", "merchant": "Shop", "paymentMethod": "UPI"%s}
				""".formatted(amount, currency, occurredAt,
				categoryId == null ? "" : ", \"categoryId\": \"" + categoryId + "\"");
		String body = mockMvc.perform(post("/api/transactions").header(USER_HEADER, user)
				.header("Idempotency-Key", UUID.randomUUID().toString())
				.contentType(MediaType.APPLICATION_JSON).content(json))
				.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	void setStatus(String user, String id, String status) throws Exception {
		mockMvc.perform(put("/api/transactions/{id}/status", id).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + status + "\"}"))
				.andExpect(status().isOk());
	}

	String confirmed(String user, String amount, String currency, String occurredAt, String categoryId)
			throws Exception {
		String id = transaction(user, amount, currency, occurredAt, categoryId);
		setStatus(user, id, "CONFIRMED");
		return id;
	}

	void deleteTransaction(String user, String id) throws Exception {
		mockMvc.perform(delete("/api/transactions/{id}", id).header(USER_HEADER, user))
				.andExpect(status().isNoContent());
	}

	/** The assignment's dataset, for one fresh user. Row numbers match the table. */
	record Dataset(String user, String row5Pending, String row2Confirmed) {
	}

	Dataset dataset() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		String transport = category(user, "Transport");

		confirmed(user, "200", "INR", "2026-12-05T10:00:00Z", food); // 1
		String row2 = confirmed(user, "300", "INR", "2026-12-10T10:00:00Z", transport); // 2
		confirmed(user, "50.5", "INR", "2026-12-31T18:29:59Z", null); // 3: 23:59:59 IST on 31 Dec
		confirmed(user, "70", "INR", "2026-12-31T18:30:00Z", food); // 4: 00:00 IST on 1 Jan
		String row5 = transaction(user, "150", "INR", "2026-12-12T10:00:00Z", null); // 5: stays PENDING
		setStatus(user, transaction(user, "100", "INR", "2026-12-12T10:00:00Z", null), "REVERSED"); // 6
		setStatus(user, transaction(user, "5000", "INR", "2026-12-12T10:00:00Z", null), "IGNORED"); // 7
		deleteTransaction(user, confirmed(user, "80", "INR", "2026-12-12T10:00:00Z", null)); // 8
		confirmed(user, "20", "USD", "2026-12-15T10:00:00Z", null); // 9
		confirmed(user, "40", "INR", "2026-11-30T18:30:00Z", null); // 10: 00:00 IST on 1 Dec
		return new Dataset(user, row5, row2);
	}

	ResultActions monthly(String user, String month, String zone) throws Exception {
		var request = get(REPORTS + "/monthly").header(USER_HEADER, user).param("month", month);
		if (zone != null) {
			request = request.param("zone", zone);
		}
		return mockMvc.perform(request);
	}

	ResultActions summary(String user, String from, String to) throws Exception {
		return mockMvc.perform(get(REPORTS + "/summary").header(USER_HEADER, user)
				.param("from", from).param("to", to));
	}

	ResultActions byCategory(String user, String month, String zone) throws Exception {
		return mockMvc.perform(get(REPORTS + "/by-category").header(USER_HEADER, user)
				.param("month", month).param("zone", zone));
	}

	/** Reads a number out of the JSON as an exact BigDecimal (never through double). */
	static BigDecimal number(String json, String path) {
		return new BigDecimal(JsonPath.read(json, path).toString());
	}

	static String body(ResultActions result) throws Exception {
		return result.andReturn().getResponse().getContentAsString();
	}

	/** The totals entry for one currency, as a map of its fields. */
	static Map<String, Object> currency(String json, String code) {
		List<Map<String, Object>> found = JsonPath.read(json, "$.totals[?(@.currency=='" + code + "')]");
		assertThat(found).as("totals entry for " + code).hasSize(1);
		return found.get(0);
	}

	static void assertTotals(Map<String, Object> entry, String confirmedTotal, int confirmedCount,
			String pendingTotal, int pendingCount) {
		assertThat(new BigDecimal(entry.get("confirmedTotal").toString())).isEqualByComparingTo(confirmedTotal);
		assertThat(((Number) entry.get("confirmedCount")).intValue()).isEqualTo(confirmedCount);
		assertThat(new BigDecimal(entry.get("pendingTotal").toString())).isEqualByComparingTo(pendingTotal);
		assertThat(((Number) entry.get("pendingCount")).intValue()).isEqualTo(pendingCount);
	}

	// ---------------------------------------------------------------------------------------------
	// the expectation table
	// ---------------------------------------------------------------------------------------------

	@Test
	void monthlyInKolkata() throws Exception {
		Dataset d = dataset();

		String json = body(monthly(d.user(), "2026-12", "Asia/Kolkata").andExpect(status().isOk()));

		assertThat((List<?>) JsonPath.read(json, "$.totals")).hasSize(2);
		assertTotals(currency(json, "INR"), "590.5", 4, "150", 1); // rows 1, 2, 3, 10 | row 5
		assertTotals(currency(json, "USD"), "20", 1, "0", 0);
		assertThat((String) JsonPath.read(json, "$.zone")).isEqualTo("Asia/Kolkata");
	}

	@Test
	void monthlyInUtc() throws Exception {
		Dataset d = dataset();

		String json = body(monthly(d.user(), "2026-12", "UTC").andExpect(status().isOk()));

		assertTotals(currency(json, "INR"), "620.5", 4, "150", 1); // rows 1, 2, 3, 4 | row 5
		assertTotals(currency(json, "USD"), "20", 1, "0", 0);
	}

	@Test
	void zoneDefaultsToUtc() throws Exception {
		Dataset d = dataset();

		String json = body(monthly(d.user(), "2026-12", null).andExpect(status().isOk()));

		assertThat((String) JsonPath.read(json, "$.zone")).isEqualTo("UTC");
		assertTotals(currency(json, "INR"), "620.5", 4, "150", 1);
	}

	@Test
	void previousMonthInUtcHasOnlyRow10() throws Exception {
		Dataset d = dataset();

		String json = body(monthly(d.user(), "2026-11", "UTC").andExpect(status().isOk()));

		assertThat((List<?>) JsonPath.read(json, "$.totals")).hasSize(1);
		assertTotals(currency(json, "INR"), "40", 1, "0", 0);
	}

	@Test
	void summaryRangeEndIsExclusive() throws Exception {
		Dataset d = dataset();

		// rows 1 (Dec 5, 10:00) and 2 (Dec 10, 10:00); row 5 is Dec 12 so it is outside
		String json = body(summary(d.user(), "2026-12-05T00:00:00Z", "2026-12-11T00:00:00Z")
				.andExpect(status().isOk()));

		assertThat((List<?>) JsonPath.read(json, "$.totals")).hasSize(1);
		assertTotals(currency(json, "INR"), "500", 2, "0", 0);

		// 'to' exactly at row 1's instant leaves it out; 'from' exactly at it takes it in
		String atRow1 = body(summary(d.user(), "2026-12-05T10:00:00Z", "2026-12-05T10:00:01Z"));
		assertTotals(currency(atRow1, "INR"), "200", 1, "0", 0);
		assertThat((List<?>) JsonPath.read(body(summary(d.user(), "2026-12-05T09:00:00Z", "2026-12-05T10:00:00Z")),
				"$.totals")).isEmpty();
	}

	@Test
	void byCategoryInKolkata() throws Exception {
		Dataset d = dataset();

		String json = body(byCategory(d.user(), "2026-12", "Asia/Kolkata").andExpect(status().isOk()));

		assertThat((List<?>) JsonPath.read(json, "$.categories")).hasSize(4);
		assertCategory(json, "INR", "Food", "200", 1);
		assertCategory(json, "INR", "Transport", "300", 1);
		assertCategory(json, "INR", "Uncategorized", "90.5", 2); // rows 3 and 10
		assertCategory(json, "USD", "Uncategorized", "20", 1);
		// ordered by currency, then name
		assertThat((List<String>) JsonPath.read(json, "$.categories[*].categoryName"))
			.containsExactly("Food", "Transport", "Uncategorized", "Uncategorized");
	}

	@Test
	void uncategorizedHasNullIdAndFoodHasNoParent() throws Exception {
		Dataset d = dataset();

		mockMvc.perform(get(REPORTS + "/by-category").header(USER_HEADER, d.user())
				.param("month", "2026-12").param("zone", "Asia/Kolkata"))
			.andExpect(jsonPath("$.categories[?(@.categoryName=='Uncategorized' && @.currency=='USD')].categoryId")
				.value(org.hamcrest.Matchers.contains((Object) null)))
			.andExpect(jsonPath("$.categories[?(@.categoryName=='Food')].parentId")
				.value(org.hamcrest.Matchers.contains((Object) null)));
	}

	void assertCategory(String json, String currency, String name, String total, int count) {
		List<Map<String, Object>> found = JsonPath.read(json,
				"$.categories[?(@.currency=='" + currency + "' && @.categoryName=='" + name + "')]");
		assertThat(found).as(name + " in " + currency).hasSize(1);
		assertThat(new BigDecimal(found.get(0).get("total").toString())).isEqualByComparingTo(total);
		assertThat(((Number) found.get(0).get("count")).intValue()).isEqualTo(count);
	}

	// ---------------------------------------------------------------------------------------------
	// boundaries and exclusions
	// ---------------------------------------------------------------------------------------------

	@Test
	void midnightBoundariesBelongToTheNewMonthInThatZone() throws Exception {
		String user = newUser();
		confirmed(user, "50.5", "INR", "2026-12-31T18:29:59Z", null); // 23:59:59 IST, still December
		confirmed(user, "70", "INR", "2026-12-31T18:30:00Z", null); // 00:00:00 IST, January

		String december = body(monthly(user, "2026-12", "Asia/Kolkata"));
		String january = body(monthly(user, "2027-01", "Asia/Kolkata"));

		assertTotals(currency(december, "INR"), "50.5", 1, "0", 0);
		assertTotals(currency(january, "INR"), "70", 1, "0", 0);
	}

	@Test
	void startOfMonthIsIncludedAndEndExcluded() throws Exception {
		String user = newUser();
		confirmed(user, "40", "INR", "2026-11-30T18:30:00Z", null); // exactly 00:00 IST on 1 Dec
		confirmed(user, "1", "INR", "2026-11-30T18:29:59Z", null); // one second earlier: November

		assertTotals(currency(body(monthly(user, "2026-12", "Asia/Kolkata")), "INR"), "40", 1, "0", 0);
		assertTotals(currency(body(monthly(user, "2026-11", "Asia/Kolkata")), "INR"), "1", 1, "0", 0);
	}

	@Test
	void reversedIgnoredAndDeletedNeverCount() throws Exception {
		String user = newUser();
		setStatus(user, transaction(user, "100", "INR", "2026-12-12T10:00:00Z", null), "REVERSED");
		setStatus(user, transaction(user, "5000", "INR", "2026-12-12T10:00:00Z", null), "IGNORED");
		deleteTransaction(user, confirmed(user, "80", "INR", "2026-12-12T10:00:00Z", null));
		deleteTransaction(user, transaction(user, "60", "INR", "2026-12-12T10:00:00Z", null)); // deleted pending

		assertThat((List<?>) JsonPath.read(body(monthly(user, "2026-12", "UTC")), "$.totals")).isEmpty();
		assertThat((List<?>) JsonPath.read(body(byCategory(user, "2026-12", "UTC")), "$.categories")).isEmpty();
	}

	// ---------------------------------------------------------------------------------------------
	// reports follow changes
	// ---------------------------------------------------------------------------------------------

	@Test
	void confirmingAPendingRowMovesItIntoTheHeadline() throws Exception {
		Dataset d = dataset();

		setStatus(d.user(), d.row5Pending(), "CONFIRMED");

		Map<String, Object> inr = currency(body(monthly(d.user(), "2026-12", "UTC")), "INR");
		assertTotals(inr, "770.5", 5, "0", 0); // 620.5 + 150, pending 150 -> 0
	}

	@Test
	void deletingACountedRowRemovesItFromTheReport() throws Exception {
		Dataset d = dataset();

		deleteTransaction(d.user(), d.row2Confirmed());

		Map<String, Object> inr = currency(body(monthly(d.user(), "2026-12", "UTC")), "INR");
		assertTotals(inr, "320.5", 3, "150", 1); // 620.5 - 300
	}

	@Test
	void reversingAConfirmedRowRemovesItFromTheReport() throws Exception {
		Dataset d = dataset();

		setStatus(d.user(), d.row2Confirmed(), "REVERSED");

		assertTotals(currency(body(monthly(d.user(), "2026-12", "UTC")), "INR"), "320.5", 3, "150", 1);
	}

	@Test
	void aCurrencyWithOnlyPendingRowsStillAppears() throws Exception {
		String user = newUser();
		transaction(user, "12", "EUR", "2026-12-12T10:00:00Z", null);

		String json = body(monthly(user, "2026-12", "UTC"));

		assertTotals(currency(json, "EUR"), "0", 0, "12", 1);
	}

	@Test
	void currenciesAreListedAlphabetically() throws Exception {
		String user = newUser();
		confirmed(user, "1", "USD", "2026-12-12T10:00:00Z", null);
		confirmed(user, "1", "EUR", "2026-12-12T10:00:00Z", null);
		confirmed(user, "1", "INR", "2026-12-12T10:00:00Z", null);

		assertThat((List<String>) JsonPath.read(body(monthly(user, "2026-12", "UTC")), "$.totals[*].currency"))
			.containsExactly("EUR", "INR", "USD");
	}

	@Test
	void aDeletedCategoryKeepsItsNameInTheReport() throws Exception {
		String user = newUser();
		String old = category(user, "Old category");
		confirmed(user, "9", "INR", "2026-12-12T10:00:00Z", old);
		mockMvc.perform(delete("/api/categories/{id}", old).header(USER_HEADER, user))
				.andExpect(status().isNoContent());

		assertCategory(body(byCategory(user, "2026-12", "UTC")), "INR", "Old category", "9", 1);
	}

	@Test
	void subCategoryReportsItsParent() throws Exception {
		String user = newUser();
		String food = category(user, "Food");
		String child = mockMvc.perform(post("/api/categories").header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\": \"Groceries\", \"parentId\": \"" + food + "\"}"))
				.andReturn().getResponse().getContentAsString();
		confirmed(user, "30", "INR", "2026-12-12T10:00:00Z", JsonPath.read(child, "$.id"));

		mockMvc.perform(get(REPORTS + "/by-category").header(USER_HEADER, user)
				.param("month", "2026-12").param("zone", "UTC"))
			.andExpect(jsonPath("$.categories[0].categoryName").value("Groceries"))
			.andExpect(jsonPath("$.categories[0].parentId").value(food));
	}

	// ---------------------------------------------------------------------------------------------
	// empty, per user, exactness
	// ---------------------------------------------------------------------------------------------

	@Test
	void aMonthWithNoDataHasEmptyTotals() throws Exception {
		Dataset d = dataset();

		monthly(d.user(), "2020-01", "UTC").andExpect(status().isOk())
			.andExpect(jsonPath("$.totals").isEmpty())
			.andExpect(jsonPath("$.month").value("2020-01"));
	}

	@Test
	void usersNeverSeeEachOthersTotals() throws Exception {
		dataset();

		String other = newUser();
		monthly(other, "2026-12", "UTC").andExpect(status().isOk()).andExpect(jsonPath("$.totals").isEmpty());
		summary(other, "2026-01-01T00:00:00Z", "2026-12-31T00:00:00Z").andExpect(jsonPath("$.totals").isEmpty());
		byCategory(other, "2026-12", "UTC").andExpect(jsonPath("$.categories").isEmpty());
	}

	@Test
	void totalsAreExact() throws Exception {
		String user = newUser();
		confirmed(user, "0.1", "INR", "2026-12-12T10:00:00Z", null);
		confirmed(user, "0.2", "INR", "2026-12-12T11:00:00Z", null);

		String json = body(monthly(user, "2026-12", "UTC"));

		// With double this would be 0.30000000000000004
		assertThat(number(json, "$.totals[0].confirmedTotal")).isEqualByComparingTo("0.3");
	}

	// ---------------------------------------------------------------------------------------------
	// bad input
	// ---------------------------------------------------------------------------------------------

	@Test
	void badMonthIsA400() throws Exception {
		monthly(newUser(), "2026-13", "UTC").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		monthly(newUser(), "abc", "UTC").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void missingMonthIsA400() throws Exception {
		mockMvc.perform(get(REPORTS + "/monthly").header(USER_HEADER, newUser()))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
			.andExpect(jsonPath("$.message").value("Missing required parameter 'month'"));
	}

	@Test
	void badZoneIsA400() throws Exception {
		monthly(newUser(), "2026-12", "Mars/Base").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		byCategory(newUser(), "2026-12", "Mars/Base").andExpect(status().isBadRequest());
	}

	@Test
	void badRangeIsA400() throws Exception {
		String user = newUser();
		summary(user, "2026-12-11T00:00:00Z", "2026-12-05T00:00:00Z").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		summary(user, "2026-12-05T00:00:00Z", "2026-12-05T00:00:00Z").andExpect(status().isBadRequest()); // from == to
		summary(user, "2025-01-01T00:00:00Z", "2026-12-05T00:00:00Z").andExpect(status().isBadRequest()); // > 366 days
		summary(user, "not-a-date", "2026-12-05T00:00:00Z").andExpect(status().isBadRequest());
	}

}
