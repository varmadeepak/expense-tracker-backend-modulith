package com.expensetracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
	static final String IDEMPOTENCY_HEADER = "Idempotency-Key";

	@Autowired
	MockMvc mockMvc;

	/** A brand-new idempotency key. Every "new" create in a test uses a different one. */
	static String newKey() {
		return UUID.randomUUID().toString();
	}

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
				.header(IDEMPOTENCY_HEADER, newKey())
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
			.header(IDEMPOTENCY_HEADER, newKey())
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
				.header(IDEMPOTENCY_HEADER, newKey())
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

	// ---------------------------------------------------------------------------------------------
	// M2: idempotent create
	// ---------------------------------------------------------------------------------------------

	/** POST with an explicit key, returning the response so the test can check status and body. */
	private org.springframework.test.web.servlet.ResultActions createWithKey(String user, String key, String body)
			throws Exception {
		return mockMvc.perform(post(BASE_URL)
				.header(USER_HEADER, user)
				.header(IDEMPOTENCY_HEADER, key)
				.contentType(MediaType.APPLICATION_JSON)
				.content(body));
	}

	private String idOf(org.springframework.test.web.servlet.ResultActions result) throws Exception {
		return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
	}

	private int totalTransactions(String user) throws Exception {
		String json = mockMvc.perform(get(BASE_URL).header(USER_HEADER, user)
				.param("from", "2026-01-01T00:00:00Z").param("to", "2027-12-31T00:00:00Z"))
			.andReturn().getResponse().getContentAsString();
		return JsonPath.read(json, "$.totalItems");
	}

	@Test
	void createWithoutIdempotencyKeyIsRejected() throws Exception {
		mockMvc.perform(post(BASE_URL)
				.header(USER_HEADER, newUser())
				.contentType(MediaType.APPLICATION_JSON)
				.content(transactionJson("1")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("Missing required header 'Idempotency-Key'"));
	}

	@Test
	void blankOrTooLongIdempotencyKeyIsRejected() throws Exception {
		String user = newUser();
		createWithKey(user, " ", transactionJson("1")).andExpect(status().isBadRequest());
		createWithKey(user, "k".repeat(101), transactionJson("1")).andExpect(status().isBadRequest());
		createWithKey(user, "k".repeat(100), transactionJson("1")).andExpect(status().isCreated());
	}

	@Test
	void sameKeyAndSameRequestReturnsTheOriginal() throws Exception {
		String user = newUser();
		String key = newKey();

		String first = idOf(createWithKey(user, key, transactionJson("1")).andExpect(status().isCreated()));
		String second = idOf(createWithKey(user, key, transactionJson("1")).andExpect(status().isCreated()));

		assertThat(second).isEqualTo(first);
		assertThat(totalTransactions(user)).isEqualTo(1);
	}

	@Test
	void equivalentRequestIsStillAReplay() throws Exception {
		String user = newUser();
		String key = newKey();

		String first = idOf(createWithKey(user, key, transactionJson("0.1", "2026-12-20T10:00:00+05:30")));
		// 0.10 is the same amount as 0.1, and 04:30Z is the same instant as 10:00+05:30
		String second = idOf(createWithKey(user, key, transactionJson("0.10", "2026-12-20T04:30:00Z"))
				.andExpect(status().isCreated()));

		assertThat(second).isEqualTo(first);
	}

	@Test
	void sameKeyWithADifferentRequestIsAConflict() throws Exception {
		String user = newUser();
		String key = newKey();
		createWithKey(user, key, transactionJson("1")).andExpect(status().isCreated());

		createWithKey(user, key, transactionJson("2"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
		assertThat(totalTransactions(user)).isEqualTo(1);
	}

	@Test
	void replayStillWorksAfterTheTransactionWasEdited() throws Exception {
		String user = newUser();
		String key = newKey();
		String id = idOf(createWithKey(user, key, transactionJson("1")));

		// The user edits the amount afterwards...
		mockMvc.perform(put(BASE_URL + "/{id}", id)
				.header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON)
				.content(transactionJson("999")))
			.andExpect(status().isOk());

		// ...a retry of the ORIGINAL request is still a replay, not a conflict (the hash is of what was sent).
		assertThat(idOf(createWithKey(user, key, transactionJson("1")).andExpect(status().isCreated()))).isEqualTo(id);
	}

	@Test
	void keysAreScopedPerUser() throws Exception {
		String key = newKey();
		String userA = newUser();
		String userB = newUser();

		String idA = idOf(createWithKey(userA, key, transactionJson("1")));
		String idB = idOf(createWithKey(userB, key, transactionJson("1")));

		assertThat(idB).isNotEqualTo(idA);
	}

	@Test
	void keyCanBeReusedAfterTheTransactionWasDeleted() throws Exception {
		String user = newUser();
		String key = newKey();
		String first = idOf(createWithKey(user, key, transactionJson("1")));
		mockMvc.perform(delete(BASE_URL + "/{id}", first).header(USER_HEADER, user)).andExpect(status().isNoContent());

		// ADR 002: the unique index only covers live rows, so the key is free again and a new row is created.
		String second = idOf(createWithKey(user, key, transactionJson("1")).andExpect(status().isCreated()));

		assertThat(second).isNotEqualTo(first);
	}

	/** The M2 "done when": 20 identical requests at the same time leave exactly one row. */
	@Test
	void twentyParallelIdenticalRequestsCreateExactlyOneTransaction() throws Exception {
		String user = newUser();
		String key = newKey();
		String body = transactionJson("42");
		int requests = 20;

		ExecutorService pool = Executors.newFixedThreadPool(requests);
		CountDownLatch ready = new CountDownLatch(requests);
		CountDownLatch go = new CountDownLatch(1);
		try {
			List<Future<String>> results = new java.util.ArrayList<>();
			for (int i = 0; i < requests; i++) {
				results.add(pool.submit(() -> {
					ready.countDown();
					go.await(); // all threads start together
					return idOf(createWithKey(user, key, body).andExpect(status().isCreated()));
				}));
			}
			ready.await();
			go.countDown();

			Set<String> ids = new HashSet<>();
			for (Future<String> result : results) {
				ids.add(result.get()); // rethrows if any request failed
			}

			assertThat(ids).hasSize(1);
			assertThat(totalTransactions(user)).isEqualTo(1);
		}
		finally {
			pool.shutdownNow();
		}
	}

	// ---------------------------------------------------------------------------------------------
	// M3: status state machine (reference tests; add the rest of the legal/illegal paths)
	// ---------------------------------------------------------------------------------------------

	/** PUT /{id}/status as the given user. */
	private org.springframework.test.web.servlet.ResultActions changeStatus(String user, String id, String status)
			throws Exception {
		return mockMvc.perform(put(BASE_URL + "/{id}/status", id)
				.header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\": \"" + status + "\"}"));
	}

	@Test
	void legalStatusChangeIsApplied() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "10");

		changeStatus(user, id, "CONFIRMED")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("CONFIRMED"));

		// and it is really stored
		assertThat((String) JsonPath.read(getTransactionJson(user, id), "$.status")).isEqualTo("CONFIRMED");
	}

	@Test
	void illegalStatusChangeIsRejectedAndNothingChanges() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "10");
		changeStatus(user, id, "REVERSED").andExpect(status().isOk()); // PENDING -> REVERSED is legal

		// REVERSED is final
		changeStatus(user, id, "CONFIRMED")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ILLEGAL_STATUS_TRANSITION"))
			.andExpect(jsonPath("$.message").value("Cannot change status from REVERSED to CONFIRMED"));

		assertThat((String) JsonPath.read(getTransactionJson(user, id), "$.status")).isEqualTo("REVERSED");
	}

	@Test
	void otherUserCannotChangeMyStatus() throws Exception {
		String owner = newUser();
		String id = createTransaction(owner, "10");

		changeStatus(newUser(), id, "CONFIRMED").andExpect(status().isNotFound());

		assertThat((String) JsonPath.read(getTransactionJson(owner, id), "$.status")).isEqualTo("PENDING");
	}

	@Test
	void missingOrUnknownStatusIsABadRequest() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "10");

		mockMvc.perform(put(BASE_URL + "/{id}/status", id).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isBadRequest());
		changeStatus(user, id, "NOT_A_STATUS").andExpect(status().isBadRequest());
	}

	// ---------------------------------------------------------------------------------------------
	// M3: status state machine
	// ---------------------------------------------------------------------------------------------

	/**
	 * Creates a transaction for the user and moves it to {@code start} through legal steps, so a test can
	 * begin from any status. (A new transaction is PENDING; the others are one legal step away.)
	 */
	String transactionInStatus(String user, String start) throws Exception {
		String id = createTransaction(user, "10");
		if (!start.equals("PENDING")) {
			changeStatus(user, id, start).andExpect(status().isOk());
		}
		return id;
	}

	/** Reads the transaction's current status through the API. */
	private String statusOf(String user, String id) throws Exception {
		return JsonPath.read(getTransactionJson(user, id), "$.status");
	}

	/** Every legal move except PENDING->CONFIRMED and PENDING->REVERSED, which are covered above. */
	@Test
	void everyLegalStatusChangeReturns200() throws Exception {
		String[][] legal = {
				{"PENDING", "CONFIRMED"}, {"PENDING", "IGNORED"}, {"PENDING", "REVERSED"},
				{"CONFIRMED", "REVERSED"}, {"CONFIRMED", "IGNORED"},
				{"IGNORED", "CONFIRMED"}};

		for (String[] move : legal) {
			String user = newUser();
			String id = transactionInStatus(user, move[0]);

			changeStatus(user, id, move[1])
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value(move[1]));
			assertThat(statusOf(user, id)).as("%s -> %s", move[0], move[1]).isEqualTo(move[1]);
		}
	}

	/** Same status, going back to PENDING, IGNORED->REVERSED, and everything out of REVERSED. */
	@Test
	void everyIllegalStatusChangeReturns409AndChangesNothing() throws Exception {
		String[][] illegal = {
				{"PENDING", "PENDING"},
				{"CONFIRMED", "CONFIRMED"}, {"CONFIRMED", "PENDING"},
				{"IGNORED", "IGNORED"}, {"IGNORED", "PENDING"}, {"IGNORED", "REVERSED"},
				{"REVERSED", "PENDING"}, {"REVERSED", "CONFIRMED"}, {"REVERSED", "IGNORED"}, {"REVERSED", "REVERSED"}};

		for (String[] move : illegal) {
			String user = newUser();
			String id = transactionInStatus(user, move[0]);

			changeStatus(user, id, move[1])
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ILLEGAL_STATUS_TRANSITION"))
				.andExpect(jsonPath("$.message")
						.value("Cannot change status from " + move[0] + " to " + move[1]));
			assertThat(statusOf(user, id)).as("%s -> %s must not change anything", move[0], move[1])
					.isEqualTo(move[0]);
		}
	}

	/** A transaction can go PENDING -> CONFIRMED -> IGNORED -> CONFIRMED -> REVERSED, and then it is stuck. */
	@Test
	void aTransactionCanTakeALongLegalPathThenGetsStuckAtReversed() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "10");

		for (String next : new String[] {"CONFIRMED", "IGNORED", "CONFIRMED", "REVERSED"}) {
			changeStatus(user, id, next).andExpect(status().isOk());
		}

		for (String next : new String[] {"PENDING", "CONFIRMED", "IGNORED", "REVERSED"}) {
			changeStatus(user, id, next).andExpect(status().isConflict());
		}
		assertThat(statusOf(user, id)).isEqualTo("REVERSED");
	}

	/** Changing status doesn't touch the other fields. */
	@Test
	void changingStatusLeavesOtherFieldsUnchanged() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "12.5");
		String before = getTransactionJson(user, id);

		changeStatus(user, id, "CONFIRMED").andExpect(status().isOk());
		String after = getTransactionJson(user, id);

		for (String field : new String[] {"id", "currency", "occurredAt", "merchant", "paymentMethod",
				"captureSource", "categoryId", "createdAt"}) {
			assertThat((Object) JsonPath.read(after, "$." + field)).as(field)
					.isEqualTo((Object) JsonPath.read(before, "$." + field));
		}
		assertThat(readAmount(after)).isEqualByComparingTo(readAmount(before));
		assertThat((String) JsonPath.read(before, "$.status")).isEqualTo("PENDING");
		assertThat((String) JsonPath.read(after, "$.status")).isEqualTo("CONFIRMED");
		assertThat((String) JsonPath.read(after, "$.updatedAt"))
				.isNotEqualTo((String) JsonPath.read(before, "$.updatedAt"));
	}

	/** A soft-deleted transaction behaves as missing. */
	@Test
	void cannotChangeStatusOfADeletedTransaction() throws Exception {
		String user = newUser();
		String id = createTransaction(user, "10");
		mockMvc.perform(delete(BASE_URL + "/{id}", id).header(USER_HEADER, user)).andExpect(status().isNoContent());

		changeStatus(user, id, "CONFIRMED").andExpect(status().isNotFound());
	}

}
