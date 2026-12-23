package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Builder;

/** Body of POST /api/categories. parentId is optional (null = top-level). */
@Builder
public record CreateCategoryRequest(
		@NotBlank @Size(max = 100) String name,
		UUID parentId) {
}
