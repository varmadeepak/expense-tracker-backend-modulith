package com.expensetracker.repository;

import com.expensetracker.entity.CategoryEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/**
 * Persistence for categories. A bare {@link Repository} on purpose (like the transaction one): only the
 * methods below exist, and every read is scoped to a user and to live rows.
 */
public interface CategoryRepository extends Repository<CategoryEntity, UUID> {

	/** Insert or update, and write to the DB now, so a unique-name violation is thrown here. */
	CategoryEntity saveAndFlush(CategoryEntity entity);

	/** WHERE id = ? AND user_id = ? AND deleted_at IS NULL */
	Optional<CategoryEntity> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

	/** The user's live categories, by name. */
	List<CategoryEntity> findByUserIdAndDeletedAtIsNullOrderByNameAsc(UUID userId);

	/** All the user's categories, deleted ones included (a transaction keeps its category after it is deleted). */
	List<CategoryEntity> findByUserId(UUID userId);

	/** True if the user has EVER had a category, deleted ones included (decides whether to seed defaults). */
	boolean existsByUserId(UUID userId);

	/** True if the category has at least one live child. */
	boolean existsByParentIdAndDeletedAtIsNull(UUID parentId);

}
