package com.expensetracker.entity;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A user's category (JPA entity for the {@code categories} table). Keep it inside the service/repository
 * layers; the API returns a DTO.
 * <p>
 * Same style as the transaction entity: built with the builder, edited with setters. Only name, parent and
 * deletedAt can change; id and userId are fixed at creation.
 * <p>
 * Max two levels (ADR 004): parentId is null for a top-level category, otherwise it points to a top-level one.
 */
@Entity
@Table(name = "categories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class CategoryEntity {

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false, length = 100)
	@Setter
	private String name;

	@Setter
	private UUID parentId;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private OffsetDateTime createdAt;

	@UpdateTimestamp
	@Column(nullable = false)
	private OffsetDateTime updatedAt;

	/** Soft delete marker: null = live. Every query must filter on it. */
	@Setter
	private OffsetDateTime deletedAt;

}
