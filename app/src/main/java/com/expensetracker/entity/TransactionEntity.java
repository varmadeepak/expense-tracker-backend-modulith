package com.expensetracker.entity;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;


import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A ledger transaction (JPA entity). Keep it inside the service/repository layers; the API returns a DTO.
 * <p>
 * The service builds new entities with the builder and edits them with setters. Only the user-editable fields have setters, so id, userId, status,
 * captureSource, sourceReference and idempotencyKey can't change after creation. The no-args
 * constructor is only there for Hibernate.
 */
@Entity
@Table(name = "transactions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class TransactionEntity {

	@Id
	private UUID id;

	@Column(nullable = false, updatable = false)
	private UUID userId;

	@Column(nullable = false, precision = 19, scale = 4)
	@Setter
	private BigDecimal amount;

	@Column(nullable = false, length = 3)
	@Setter
	private String currency;

	@Column(nullable = false)
	@Setter
	private OffsetDateTime occurredAt;

	@Setter
	private String merchant;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	@Setter
	private PaymentMethod paymentMethod;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private CaptureSource captureSource;

	private String sourceReference;

	/** Chosen by the client (Idempotency-Key header). Unique per user among live rows. Fixed at creation. */
	@Column(nullable = false, updatable = false, length = 100)
	private String idempotencyKey;

	/** SHA-256 hex of the create request. Fixed at creation, so later edits don't change what counts as a replay. */
	@Column(nullable = false, updatable = false, length = 64)
	private String requestHash;

	/** Changed only by the status endpoint, after TransactionStatus.canMoveTo says the move is allowed. */
	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	@Setter
	private TransactionStatus status;

	@Setter
	private UUID categoryId;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private OffsetDateTime createdAt;

	@UpdateTimestamp
	@Column(nullable = false)
	private OffsetDateTime updatedAt;

	/** Soft delete marker: null = live. Set by the service on delete; every query must filter on it. */
	@Setter
	private OffsetDateTime deletedAt;

}
