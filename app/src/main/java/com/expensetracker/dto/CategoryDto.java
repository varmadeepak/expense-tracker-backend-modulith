package com.expensetracker.dto;

import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Builder;

/** What API callers get back for a category. userId and deletedAt are left out on purpose. */
@Builder
public record CategoryDto(
		UUID id,
		String name,
		UUID parentId,
		OffsetDateTime createdAt,
		OffsetDateTime updatedAt) {
}
