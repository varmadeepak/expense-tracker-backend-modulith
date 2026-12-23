package com.expensetracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
 * API tests for categories (M3): CRUD, the two-level hierarchy, soft delete, default categories, ownership,
 * and using a category on a transaction.
 * <p>
 * Every test uses its own random user, so tests never see each other's categories.
 * Note: a user's FIRST call to GET /api/categories creates the default categories (see DefaultCategorySeeder),
 * so tests that count categories either use users that never list, or account for the defaults.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class CategoryApiTests {

	static final String CATEGORIES = "/api/categories";
	static final String TRANSACTIONS = "/api/transactions";
	static final String USER_HEADER = "X-Dev-User";
	/** What the default seed creates: 7 top-level categories and 2 sub-categories of Food. */
	static final int DEFAULT_COUNT = 9;

	@Autowired
	MockMvc mockMvc;

	// ---------------------------------------------------------------------------------------------
	// helpers
	// ---------------------------------------------------------------------------------------------

	static String newUser() {
		return UUID.randomUUID().toString();
	}

	static String categoryJson(String name, String parentId) {
		return parentId == null
				? "{\"name\": \"%s\"}".formatted(name)
				: "{\"name\": \"%s\", \"parentId\": \"%s\"}".formatted(name, parentId);
	}

	ResultActions createCategory(String user, String name, String parentId) throws Exception {
		return mockMvc.perform(post(CATEGORIES).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(categoryJson(name, parentId)));
	}

	/** Creates a category, expects 201, and returns its id. */
	String category(String user, String name, String parentId) throws Exception {
		String body = createCategory(user, name, parentId).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$.id");
	}

	ResultActions updateCategory(String user, String id, String name, String parentId) throws Exception {
		return mockMvc.perform(put(CATEGORIES + "/{id}", id).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(categoryJson(name, parentId)));
	}

	ResultActions deleteCategory(String user, String id) throws Exception {
		return mockMvc.perform(delete(CATEGORIES + "/{id}", id).header(USER_HEADER, user));
	}

	ResultActions getCategory(String user, String id) throws Exception {
		return mockMvc.perform(get(CATEGORIES + "/{id}", id).header(USER_HEADER, user));
	}

	/** The names of the user's live categories, in the order the API returns them. */
	List<String> categoryNames(String user) throws Exception {
		String body = mockMvc.perform(get(CATEGORIES).header(USER_HEADER, user)).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return JsonPath.read(body, "$[*].name");
	}

	String transactionJson(String categoryId) {
		return """
				{"amount": "10", "currency": "INR", "occurredAt": "2026-12-20T10:00:00Z",
				 "merchant": "Cafe", "paymentMethod": "UPI"%s}
				""".formatted(categoryId == null ? "" : ", \"categoryId\": \"" + categoryId + "\"");
	}

	ResultActions createTransaction(String user, String key, String categoryId) throws Exception {
		return mockMvc.perform(post(TRANSACTIONS).header(USER_HEADER, user).header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON).content(transactionJson(categoryId)));
	}

	// ---------------------------------------------------------------------------------------------
	// CRUD
	// ---------------------------------------------------------------------------------------------

	@Test
	void createGetRenameAndDelete() throws Exception {
		String user = newUser();

		String body = createCategory(user, "  Pets  ", null)
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", org.hamcrest.Matchers.startsWith(CATEGORIES + "/")))
			.andExpect(jsonPath("$.name").value("Pets")) // trimmed
			.andExpect(jsonPath("$.parentId").doesNotExist())
			.andReturn().getResponse().getContentAsString();
		String id = JsonPath.read(body, "$.id");

		getCategory(user, id).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Pets"));

		updateCategory(user, id, "Pet care", null).andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("Pet care"));
		getCategory(user, id).andExpect(jsonPath("$.name").value("Pet care"));

		deleteCategory(user, id).andExpect(status().isNoContent());
		getCategory(user, id).andExpect(status().isNotFound());
		deleteCategory(user, id).andExpect(status().isNotFound()); // already gone
	}

	@Test
	void blankOrTooLongNameIsRejected() throws Exception {
		String user = newUser();
		createCategory(user, "   ", null).andExpect(status().isBadRequest());
		createCategory(user, "x".repeat(101), null).andExpect(status().isBadRequest());
		createCategory(user, "x".repeat(100), null).andExpect(status().isCreated());
	}

	@Test
	void unknownCategoryIsNotFound() throws Exception {
		getCategory(newUser(), UUID.randomUUID().toString()).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	// ---------------------------------------------------------------------------------------------
	// names
	// ---------------------------------------------------------------------------------------------

	@Test
	void duplicateNameIsAConflictEvenWithDifferentCase() throws Exception {
		String user = newUser();
		category(user, "Gym", null);

		createCategory(user, "Gym", null).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CATEGORY_NAME_TAKEN"));
		createCategory(user, " gYm ", null).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CATEGORY_NAME_TAKEN"));
	}

	@Test
	void renamingToAnExistingNameIsAConflict() throws Exception {
		String user = newUser();
		category(user, "Gym", null);
		String other = category(user, "Yoga", null);

		updateCategory(user, other, "gym", null).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CATEGORY_NAME_TAKEN"));
		// keeping its own name is fine
		updateCategory(user, other, "Yoga", null).andExpect(status().isOk());
	}

	@Test
	void sameNameForDifferentUsersIsFine() throws Exception {
		String name = "Shared-" + UUID.randomUUID();
		String idA = category(newUser(), name, null);
		String idB = category(newUser(), name, null);

		assertThat(idB).isNotEqualTo(idA);
	}

	@Test
	void nameCanBeReusedAfterDelete() throws Exception {
		String user = newUser();
		String first = category(user, "Gym", null);
		deleteCategory(user, first).andExpect(status().isNoContent());

		String second = category(user, "Gym", null);

		assertThat(second).isNotEqualTo(first);
	}

	// ---------------------------------------------------------------------------------------------
	// hierarchy (max two levels)
	// ---------------------------------------------------------------------------------------------

	@Test
	void aChildPointsToItsParent() throws Exception {
		String user = newUser();
		String parent = category(user, "Fitness", null);

		String child = category(user, "Gym", parent);

		getCategory(user, child).andExpect(jsonPath("$.parentId").value(parent));
	}

	@Test
	void aChildOfAChildIsRejected() throws Exception {
		String user = newUser();
		String parent = category(user, "Fitness", null);
		String child = category(user, "Gym", parent);

		createCategory(user, "Machines", child).andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
	}

	@Test
	void aMissingOrForeignOrDeletedParentGivesTheSameError() throws Exception {
		String user = newUser();
		String foreign = category(newUser(), "Theirs", null);
		String deleted = category(user, "Gone", null);
		deleteCategory(user, deleted).andExpect(status().isNoContent());

		for (String parentId : new String[] {UUID.randomUUID().toString(), foreign, deleted}) {
			createCategory(user, "Child-" + UUID.randomUUID(), parentId)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Parent category not found"));
		}
	}

	@Test
	void aCategoryCannotBeItsOwnParent() throws Exception {
		String user = newUser();
		String id = category(user, "Loop", null);

		updateCategory(user, id, "Loop", id).andExpect(status().isBadRequest());
	}

	@Test
	void aCategoryWithChildrenCannotBecomeAChild() throws Exception {
		String user = newUser();
		String top = category(user, "Fitness", null);
		category(user, "Gym", top);
		String other = category(user, "Health", null);

		updateCategory(user, top, "Fitness", other).andExpect(status().isBadRequest());
	}

	@Test
	void aCategoryCanBeMovedUnderAParentAndBackToTheTop() throws Exception {
		String user = newUser();
		String parent = category(user, "Fitness", null);
		String id = category(user, "Gym", null);

		updateCategory(user, id, "Gym", parent).andExpect(status().isOk()).andExpect(jsonPath("$.parentId").value(parent));
		updateCategory(user, id, "Gym", null).andExpect(status().isOk()).andExpect(jsonPath("$.parentId").doesNotExist());
	}

	@Test
	void deletingAParentWithALiveChildIsAConflictUntilTheChildIsGone() throws Exception {
		String user = newUser();
		String parent = category(user, "Fitness", null);
		String child = category(user, "Gym", parent);

		deleteCategory(user, parent).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CATEGORY_HAS_CHILDREN"));
		getCategory(user, parent).andExpect(status().isOk()); // still there

		deleteCategory(user, child).andExpect(status().isNoContent());
		deleteCategory(user, parent).andExpect(status().isNoContent());
	}

	// ---------------------------------------------------------------------------------------------
	// default categories
	// ---------------------------------------------------------------------------------------------

	@Test
	void firstListCreatesTheDefaultsAndSecondListDoesNotRepeatThem() throws Exception {
		String user = newUser();

		List<String> first = categoryNames(user);
		List<String> second = categoryNames(user);

		assertThat(first).hasSize(DEFAULT_COUNT)
			.contains("Food", "Groceries", "Eating out", "Transport", "Housing", "Shopping", "Health",
					"Entertainment", "Other")
			.isSorted();
		assertThat(second).isEqualTo(first);
	}

	@Test
	void defaultSubCategoriesPointToTheirParent() throws Exception {
		String user = newUser();
		String body = mockMvc.perform(get(CATEGORIES).header(USER_HEADER, user))
				.andReturn().getResponse().getContentAsString();

		String foodId = JsonPath.<List<String>>read(body, "$[?(@.name == 'Food')].id").get(0);
		List<String> groceriesParent = JsonPath.read(body, "$[?(@.name == 'Groceries')].parentId");

		assertThat(groceriesParent).containsExactly(foodId);
	}

	@Test
	void aUserWhoCreatesACategoryFirstDoesNotGetTheDefaults() throws Exception {
		String user = newUser();
		category(user, "Mine", null);

		// Defaults are only seeded for a user who has never had any category, and this user now has one.
		assertThat(categoryNames(user)).containsExactly("Mine");
	}

	@Test
	void deletingEverythingDoesNotBringTheDefaultsBack() throws Exception {
		String user = newUser();
		String body = mockMvc.perform(get(CATEGORIES).header(USER_HEADER, user))
				.andReturn().getResponse().getContentAsString();
		List<String> ids = JsonPath.read(body, "$[*].id");
		List<String> parentIds = JsonPath.read(body, "$[*].parentId");

		// children first (a category with a live child can't be deleted), then the rest
		for (int i = 0; i < ids.size(); i++) {
			if (parentIds.get(i) != null) {
				deleteCategory(user, ids.get(i)).andExpect(status().isNoContent());
			}
		}
		for (int i = 0; i < ids.size(); i++) {
			if (parentIds.get(i) == null) {
				deleteCategory(user, ids.get(i)).andExpect(status().isNoContent());
			}
		}

		assertThat(categoryNames(user)).isEmpty();
		assertThat(categoryNames(user)).isEmpty(); // and still empty on the next call
	}

	/** Two or more first requests at the same time must leave exactly one set of defaults. */
	@Test
	void parallelFirstListsCreateOneSetOfDefaults() throws Exception {
		String user = newUser();
		int requests = 10;

		ExecutorService pool = Executors.newFixedThreadPool(requests);
		CountDownLatch ready = new CountDownLatch(requests);
		CountDownLatch go = new CountDownLatch(1);
		try {
			List<Future<ResultActions>> results = new ArrayList<>();
			for (int i = 0; i < requests; i++) {
				results.add(pool.submit(() -> {
					ready.countDown();
					go.await();
					return mockMvc.perform(get(CATEGORIES).header(USER_HEADER, user)).andExpect(status().isOk());
				}));
			}
			ready.await();
			go.countDown();
			for (Future<ResultActions> result : results) {
				result.get(); // rethrows if any request failed
			}

			assertThat(categoryNames(user)).hasSize(DEFAULT_COUNT);
		}
		finally {
			pool.shutdownNow();
		}
	}

	// ---------------------------------------------------------------------------------------------
	// ownership
	// ---------------------------------------------------------------------------------------------

	@Test
	void otherUserCannotSeeRenameOrDeleteMyCategory() throws Exception {
		String owner = newUser();
		String other = newUser();
		String id = category(owner, "Private", null);

		getCategory(other, id).andExpect(status().isNotFound());
		updateCategory(other, id, "Hacked", null).andExpect(status().isNotFound());
		deleteCategory(other, id).andExpect(status().isNotFound());

		getCategory(owner, id).andExpect(jsonPath("$.name").value("Private"));
		assertThat(categoryNames(other)).doesNotContain("Private");
	}

	// ---------------------------------------------------------------------------------------------
	// categories on transactions
	// ---------------------------------------------------------------------------------------------

	@Test
	void aTransactionCanUseMyCategory() throws Exception {
		String user = newUser();
		String id = category(user, "Gym", null);

		createTransaction(user, UUID.randomUUID().toString(), id)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.categoryId").value(id));
	}

	@Test
	void aMissingOrForeignOrDeletedCategoryOnATransactionGivesTheSameError() throws Exception {
		String user = newUser();
		String foreign = category(newUser(), "Theirs", null);
		String deleted = category(user, "Gone", null);
		deleteCategory(user, deleted).andExpect(status().isNoContent());

		for (String categoryId : new String[] {UUID.randomUUID().toString(), foreign, deleted}) {
			createTransaction(user, UUID.randomUUID().toString(), categoryId)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.message").value("Category not found"));
		}
	}

	@Test
	void updatingATransactionChecksANewCategory() throws Exception {
		String user = newUser();
		String body = createTransaction(user, UUID.randomUUID().toString(), null).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String txId = JsonPath.read(body, "$.id");
		String mine = category(user, "Gym", null);
		String foreign = category(newUser(), "Theirs", null);

		mockMvc.perform(put(TRANSACTIONS + "/{id}", txId).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(transactionJson(foreign)))
			.andExpect(status().isBadRequest());
		mockMvc.perform(put(TRANSACTIONS + "/{id}", txId).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(transactionJson(mine)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.categoryId").value(mine));
	}

	@Test
	void aTransactionKeepsItsCategoryAfterTheCategoryIsDeletedAndCanStillBeEdited() throws Exception {
		String user = newUser();
		String cat = category(user, "Gym", null);
		String body = createTransaction(user, UUID.randomUUID().toString(), cat).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		String txId = JsonPath.read(body, "$.id");

		deleteCategory(user, cat).andExpect(status().isNoContent());

		// still shows the category it had...
		mockMvc.perform(get(TRANSACTIONS + "/{id}", txId).header(USER_HEADER, user))
			.andExpect(jsonPath("$.categoryId").value(cat));
		// ...and an edit that doesn't change the category is accepted
		mockMvc.perform(put(TRANSACTIONS + "/{id}", txId).header(USER_HEADER, user)
				.contentType(MediaType.APPLICATION_JSON).content(transactionJson(cat)))
			.andExpect(status().isOk());
	}

	/** The M2 idempotency guarantee must survive: a retry of an old create works even if its category is gone. */
	@Test
	void replayOfACreateStillWorksAfterItsCategoryWasDeleted() throws Exception {
		String user = newUser();
		String key = UUID.randomUUID().toString();
		String cat = category(user, "Gym", null);
		String first = createTransaction(user, key, cat).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		deleteCategory(user, cat).andExpect(status().isNoContent());
		String replay = createTransaction(user, key, cat).andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();

		assertThat((String) JsonPath.read(replay, "$.id")).isEqualTo(JsonPath.read(first, "$.id"));
	}

}
