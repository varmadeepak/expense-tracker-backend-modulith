package com.expensetracker.repository;

import com.expensetracker.entity.CategoryBudgetEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Persistence for category budgets. Bare repository: only these user-scoped methods exist. */
public interface CategoryBudgetRepository extends Repository<CategoryBudgetEntity, UUID> {

	/** Insert or update and write now, so a unique violation is thrown here. */
	CategoryBudgetEntity saveAndFlush(CategoryBudgetEntity entity);

	Optional<CategoryBudgetEntity> findByUserIdAndCategoryIdAndCurrency(UUID userId, UUID categoryId, String currency);

	List<CategoryBudgetEntity> findByUserId(UUID userId);

	/** Hard delete (needs a transaction). Returns how many rows were removed: 0 = there was none. */
	long deleteByUserIdAndCategoryIdAndCurrency(UUID userId, UUID categoryId, String currency);

}
