package com.expensetracker.repository;

import com.expensetracker.entity.TransactionEntity;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

/**
 * Persistence for transactions.
 * <p>
 * Extends the bare {@link Repository} marker, not JpaRepository, on purpose: only the methods
 * declared here exist, and every read/delete is scoped to a user. There is no findById/findAll/deleteById
 * that could leak another user's data.
 */
public interface TransactionRepository extends Repository<TransactionEntity, UUID> {

	/** Insert or update. Returns the saved instance (use it, not the argument). */
	TransactionEntity save(TransactionEntity entity);

	/** Save and write to the DB immediately, so generated values like updatedAt are set on the returned entity. */
	TransactionEntity saveAndFlush(TransactionEntity entity);

	/** SELECT ... WHERE id = ? AND user_id = ? AND deleted_at IS NULL */
	Optional<TransactionEntity> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

	/** SELECT ... WHERE user_id = ? AND idempotency_key = ? AND deleted_at IS NULL (matches the partial unique index) */
	Optional<TransactionEntity> findByUserIdAndIdempotencyKeyAndDeletedAtIsNull(UUID userId, String idempotencyKey);

	/**
	 * A user's transactions with from <= occurredAt < to (half-open range), one page at a time.
	 * <p>
	 * SELECT ... WHERE user_id = ? AND deleted_at IS NULL AND occurred_at >= ? AND occurred_at < ? + LIMIT/OFFSET from pageable
	 */
	Page<TransactionEntity> findByUserIdAndDeletedAtIsNullAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
			UUID userId, OffsetDateTime from, OffsetDateTime to, Pageable pageable);

}
