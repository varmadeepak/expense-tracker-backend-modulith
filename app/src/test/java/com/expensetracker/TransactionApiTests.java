package com.expensetracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

/**
 * API tests for the transaction endpoints: real app, real Postgres (Testcontainers), requests via MockMvc.
 * <p>
 * Isolation between tests: each test uses its own random user ({@link #newUser()}). Every query filters by
 * user, so one test never sees another test's data and nothing needs cleaning up.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class TransactionApiTests {

	static final String BASE_URL = "/api/transactions";
	/** DevCurrentUser reads the caller from this header (dev profile only). */
	static final String USER_HEADER = "X-Dev-User";

	@Autowired
	MockMvc mockMvc;

	/** A brand-new user id. Use it as the header value to act as that user. */
	static String newUser() {
		return UUID.randomUUID().toString();
	}

	/** Request body for create/update. Amount is a string on purpose, so the test controls the exact digits. */
	static String transactionJson(String amount) {
		return transactionJson(amount, "2026-12-20T10:00:00+05:30");
	}

	/** Same, with a chosen occurredAt (ISO-8601 with offset), for tests that care about dates. */
	static String transactionJson(String amount, String occurredAt) {
		return """
				{
				  "amount": "%s",
				  "currency": "INR",
				  "occurredAt": "%s",
				  "merchant": "Cafe",
				  "paymentMethod": "UPI"
				}
				""".formatted(amount, occurredAt);
	}

	/** Like createTransaction, with a chosen occurredAt. */
	String createTransactionAt(String user, String amount, String occurredAt) throws Exception {
		String responseJson = mockMvc.perform(post(BASE_URL)
				.header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON)
				.content(transactionJson(amount, occurredAt)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(responseJson, "$.id");
	}
	@Test
	void testOtherUserCannotTouchMyTransaction() throws Exception {
		var userA = newUser();
		var userB = newUser();

		String createdJson = mockMvc.perform(post(BASE_URL)
			.header(USER_HEADER, userA)
			.contentType(MediaType.APPLICATION_JSON)
			.content(transactionJson("0.1")))
		.andExpect(status().isCreated())
		.andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(createdJson, "$.id");

		mockMvc.perform(get(BASE_URL + "/{id}", id)
			.header(USER_HEADER, userB))
		.andExpect(status().isNotFound());

		mockMvc.perform(put(BASE_URL + "/{id}", id)
			.header(USER_HEADER, userB)
			.contentType(MediaType.APPLICATION_JSON)
			.content(transactionJson("0.2")))
		.andExpect(status().isNotFound());

		mockMvc.perform(delete(BASE_URL + "/{id}", id)
			.header(USER_HEADER, userB))
		.andExpect(status().isNotFound());

		// A still sees the original, unchanged (B's delete and update did nothing).
		assertThat(readAmount(getTransactionJson(userA, id))).isEqualByComparingTo("0.1");
	}

	/** POSTs a transaction as the given user, checks for 201, and returns the new transaction's id. */
	String createTransaction(String user, String amount) throws Exception {
		String responseJson = mockMvc.perform(post(BASE_URL)
				.header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON)
				.content(transactionJson(amount)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(responseJson, "$.id");
	}

	/** GETs one transaction as the given user and returns the response body as JSON text. */
	String getTransactionJson(String user, String id) throws Exception {
		return mockMvc.perform(get(BASE_URL + "/{id}", id)
				.header(USER_HEADER, user))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
	}

	// ---------------------------------------------------------------------------------------------
	// Example test to copy the style from. Money must round-trip exactly.
	// ---------------------------------------------------------------------------------------------

	@Test
	void smallDecimalAmountsRoundTrip() throws Exception {
		String user = newUser();

		String id1 = createTransaction(user, "0.1");
		String id2 = createTransaction(user, "0.2");

		BigDecimal amount1 = readAmount(getTransactionJson(user, id1));
		BigDecimal amount2 = readAmount(getTransactionJson(user, id2));

		// isEqualByComparingTo = compareTo: 0.1 equals 0.1000. (BigDecimal.equals would say they differ.)
		assertThat(amount1).isEqualByComparingTo("0.1");
		assertThat(amount2).isEqualByComparingTo("0.2");
		// And the sum has no floating-point error: with double, 0.1 + 0.2 = 0.30000000000000004.
		assertThat(amount1.add(amount2)).isEqualByComparingTo("0.3");
	}

	/** Reads "$.amount" as a BigDecimal. Parsing the JSON number as text avoids any double conversion. */
	static BigDecimal readAmount(String json) {
		return new BigDecimal(JsonPath.read(json, "$.amount").toString());
	}

	@Test
	void largestAmountRoundTrips() throws Exception {
		String user = newUser();

		// 15 digits before the point and 4 after: the widest value the validation and NUMERIC(19,4) allow.
		String id = createTransaction(user, "12345678901234.5678");

		assertThat(readAmount(getTransactionJson(user, id))).isEqualByComparingTo("12345678901234.5678");
	}

	@Test
	void deletedTransactionIsHidden() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "5");

		mockMvc.perform(delete(BASE_URL + "/{id}", id).header(USER_HEADER, user))
			.andExpect(status().isNoContent());

		// get -> 404
		mockMvc.perform(get(BASE_URL + "/{id}", id).header(USER_HEADER, user))
			.andExpect(status().isNotFound());
		// list -> empty
		mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2026-12-01T00:00:00Z").param("to", "2027-01-01T00:00:00Z"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalItems").value(0));
		// a second delete -> 404, same as "it doesn't exist"
		mockMvc.perform(delete(BASE_URL + "/{id}", id).header(USER_HEADER, user))
			.andExpect(status().isNotFound());
	}

	@Test
	void unknownIdReturnsNotFoundWithCode() throws Exception {
		mockMvc.perform(get(BASE_URL + "/{id}", UUID.randomUUID()).header(USER_HEADER, newUser()))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void listIsPagedAndFilteredByDateRange() throws Exception {
		String user = newUser();
		createTransactionAt(user, "1", "2026-12-10T10:00:00Z");
		createTransactionAt(user, "2", "2026-12-15T10:00:00Z");
		createTransactionAt(user, "3", "2026-12-20T10:00:00Z");

		// 3 in range, page size 2: first page has 2 items, 3 total, 2 pages. Newest first.
		mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2026-12-01T00:00:00Z").param("to", "2027-01-01T00:00:00Z")
				.param("page", "0").param("size", "2"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.totalItems").value(3))
			.andExpect(jsonPath("$.totalPages").value(2))
			.andExpect(jsonPath("$.items[0].occurredAt").value("2026-12-20T10:00:00Z"));

		// second page has the remaining one
		mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2026-12-01T00:00:00Z").param("to", "2027-01-01T00:00:00Z")
				.param("page", "1").param("size", "2"))
			.andExpect(jsonPath("$.items.length()").value(1));

		// a range that excludes the oldest one (Dec 10); "to" is exclusive
		mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2026-12-12T00:00:00Z").param("to", "2027-01-01T00:00:00Z"))
			.andExpect(jsonPath("$.totalItems").value(2));

		// "from" must be before "to"
		mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2027-01-01T00:00:00Z").param("to", "2026-12-01T00:00:00Z"))
			.andExpect(status().isBadRequest());
	}

}
