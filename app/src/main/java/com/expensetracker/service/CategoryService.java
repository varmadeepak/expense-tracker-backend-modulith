package com.expensetracker.service;

import com.expensetracker.dto.CategoryDto;
import com.expensetracker.dto.CreateCategoryRequest;
import com.expensetracker.dto.UpdateCategoryRequest;
import java.util.List;
import java.util.UUID;

/**
 * Category operations, used by the REST controller. Like TransactionService, no method takes a userId:
 * the owner always comes from CurrentUser.
 */
public interface CategoryService {

	/**
	 * @throws com.expensetracker.exception.ValidationFailedException if the parent is missing, not the caller's,
	 *         or not top-level
	 * @throws com.expensetracker.exception.ConflictException {@code CATEGORY_NAME_TAKEN}
	 */
	CategoryDto create(CreateCategoryRequest request);

	/**
	 * All the caller's live categories, by name. The first time a user ever lists, the default categories are
	 * created for them.
	 */
	List<CategoryDto> list();

	CategoryDto get(UUID id);

	CategoryDto update(UUID id, UpdateCategoryRequest request);

	/**
	 * Soft delete.
	 *
	 * @throws com.expensetracker.exception.ConflictException {@code CATEGORY_HAS_CHILDREN} if it still has
	 *         live sub-categories
	 */
	void delete(UUID id);

}
