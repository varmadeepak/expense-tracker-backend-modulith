package com.expensetracker.service;

import com.expensetracker.entity.CategoryEntity;
import com.expensetracker.repository.CategoryRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the starter categories for a user, all in ONE transaction: either the whole set exists or none.
 * <p>
 * It is a separate bean (and not a method of CategoryServiceImpl) so that the {@code @Transactional} applies:
 * a call from inside the same class would skip the proxy and run with no transaction.
 */
@Component
@RequiredArgsConstructor
public class DefaultCategorySeeder {

	/** Top-level name -> its sub-categories. */
	static final Map<String, List<String>> DEFAULTS = new LinkedHashMap<>();
	static {
		DEFAULTS.put("Food", List.of("Groceries", "Eating out"));
		DEFAULTS.put("Transport", List.of());
		DEFAULTS.put("Housing", List.of());
		DEFAULTS.put("Shopping", List.of());
		DEFAULTS.put("Health", List.of());
		DEFAULTS.put("Entertainment", List.of());
		DEFAULTS.put("Other", List.of());
	}

	/** Number of categories the defaults create (top-level plus sub-categories). */
	static final int DEFAULT_COUNT = DEFAULTS.size() + DEFAULTS.values().stream().mapToInt(List::size).sum();

	private final CategoryRepository categoryRepository;

	/**
	 * If two first-time requests race, the unique name index makes the loser's whole transaction fail with a
	 * DataIntegrityViolationException. The caller treats that as "someone else seeded".
	 */
	@Transactional
	public void seed(UUID userId) {
		DEFAULTS.forEach((name, children) -> {
			CategoryEntity parent = categoryRepository.saveAndFlush(newCategory(userId, name, null));
			children.forEach(child -> categoryRepository.saveAndFlush(newCategory(userId, child, parent.getId())));
		});
	}

	private static CategoryEntity newCategory(UUID userId, String name, UUID parentId) {
		return CategoryEntity.builder()
				.id(UUID.randomUUID())
				.userId(userId)
				.name(name)
				.parentId(parentId)
				.build();
	}

}
