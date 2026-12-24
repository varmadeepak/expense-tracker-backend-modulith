package com.expensetracker.repository;

import com.expensetracker.entity.UserBudgetEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/** Persistence for overall budgets. Bare repository: only these user-scoped methods exist. */
public interface UserBudgetRepository extends Repository<UserBudgetEntity, UUID> {

	/** Insert or update and write now, so a unique violation is thrown here. */
	UserBudgetEntity saveAndFlush(UserBudgetEntity entity);

	Optional<UserBudgetEntity> findByUserIdAndCurrency(UUID userId, String currency);

	List<UserBudgetEntity> findByUserIdOrderByCurrencyAsc(UUID userId);

	/** Hard delete (needs a transaction). Returns how many rows were removed: 0 = there was none. */
	long deleteByUserIdAndCurrency(UUID userId, String currency);

}
