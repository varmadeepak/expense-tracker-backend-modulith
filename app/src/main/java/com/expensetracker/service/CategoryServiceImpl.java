package com.expensetracker.service;

import com.expensetracker.dto.CategoryDto;
import com.expensetracker.dto.CreateCategoryRequest;
import com.expensetracker.dto.UpdateCategoryRequest;
import com.expensetracker.entity.CategoryEntity;
import com.expensetracker.exception.ConflictException;
import com.expensetracker.exception.NotFoundException;
import com.expensetracker.exception.ValidationFailedException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.security.CurrentUser;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Category business logic. Every query filters by currentUser.currentUserId() and by live rows.
 * <p>
 * None of the write methods is @Transactional. Each save runs in its own short transaction, so a
 * unique-name violation can be caught here and turned into a 409 (same reasoning as ADR 003).
 */
@Service
@RequiredArgsConstructor
class CategoryServiceImpl implements CategoryService {

	private final CurrentUser currentUser;
	private final CategoryRepository categoryRepository;
	private final DefaultCategorySeeder defaultCategorySeeder;

	@Override
	public CategoryDto create(CreateCategoryRequest request) {
		UUID userId = currentUser.currentUserId().value();
		requireValidParent(userId, null, request.parentId());

		CategoryEntity category = CategoryEntity.builder()
				.id(UUID.randomUUID())
				.userId(userId)
				.name(request.name().strip())
				.parentId(request.parentId())
				.build();
		return saveOrNameTaken(category);
	}

	@Override
	public List<CategoryDto> list() {
		UUID userId = currentUser.currentUserId().value();
		if (!categoryRepository.existsByUserId(userId)) {
			try {
				defaultCategorySeeder.seed(userId);
			}
			catch (DataIntegrityViolationException e) {
				// A parallel first request seeded at the same moment and won. Nothing to do: list what it created.
			}
		}
		return categoryRepository.findByUserIdAndDeletedAtIsNullOrderByNameAsc(userId).stream()
				.map(CategoryServiceImpl::toDto)
				.toList();
	}

	@Override
	public CategoryDto get(UUID id) {
		return toDto(findOwnedOrThrow(id));
	}

	@Override
	public CategoryDto update(UUID id, UpdateCategoryRequest request) {
		UUID userId = currentUser.currentUserId().value();
		CategoryEntity category = findOwnedOrThrow(id);
		requireValidParent(userId, id, request.parentId());
		if (request.parentId() != null && categoryRepository.existsByParentIdAndDeletedAtIsNull(id)) {
			throw new ValidationFailedException("A category that has sub-categories cannot become a sub-category");
		}

		category.setName(request.name().strip());
		category.setParentId(request.parentId());
		return saveOrNameTaken(category);
	}

	@Override
	public void delete(UUID id) {
		CategoryEntity category = findOwnedOrThrow(id);
		if (categoryRepository.existsByParentIdAndDeletedAtIsNull(id)) {
			throw new ConflictException("CATEGORY_HAS_CHILDREN", "Delete or move its sub-categories first");
		}
		category.setDeletedAt(OffsetDateTime.now());
		categoryRepository.saveAndFlush(category);
	}

	/** Missing, deleted or someone else's all give the same 404. */
	private CategoryEntity findOwnedOrThrow(UUID id) {
		return categoryRepository
				.findByIdAndUserIdAndDeletedAtIsNull(id, currentUser.currentUserId().value())
				.orElseThrow(() -> new NotFoundException("Category not found"));
	}

	/**
	 * A parent must be one of the caller's live, top-level categories (max two levels). A missing parent and
	 * someone else's parent give the same message, so a caller can't probe which ids exist.
	 *
	 * @param selfId the category being updated, or null on create
	 */
	private void requireValidParent(UUID userId, UUID selfId, UUID parentId) {
		if (parentId == null) {
			return;
		}
		if (parentId.equals(selfId)) {
			throw new ValidationFailedException("A category cannot be its own parent");
		}
		CategoryEntity parent = categoryRepository.findByIdAndUserIdAndDeletedAtIsNull(parentId, userId)
				.orElseThrow(() -> new ValidationFailedException("Parent category not found"));
		if (parent.getParentId() != null) {
			throw new ValidationFailedException("The parent must be a top-level category");
		}
	}

	/** The unique name index is the real guard; a violation means the name is already used by a live category. */
	private CategoryDto saveOrNameTaken(CategoryEntity category) {
		try {
			return toDto(categoryRepository.saveAndFlush(category));
		}
		catch (DataIntegrityViolationException e) {
			throw new ConflictException("CATEGORY_NAME_TAKEN", "You already have a category with this name");
		}
	}

	private static CategoryDto toDto(CategoryEntity category) {
		return CategoryDto.builder()
				.id(category.getId())
				.name(category.getName())
				.parentId(category.getParentId())
				.createdAt(category.getCreatedAt())
				.updatedAt(category.getUpdatedAt())
				.build();
	}

}
