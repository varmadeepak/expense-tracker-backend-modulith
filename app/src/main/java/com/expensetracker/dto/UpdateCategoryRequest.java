package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Builder;

/** Body of PUT /api/categories/{id}: a full replacement. parentId null moves the category to the top level. */
@Builder
public record UpdateCategoryRequest(
		@NotBlank @Size(max = 100) String name,
		UUID parentId) {
}
