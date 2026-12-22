package com.expensetracker.transaction.internal;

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
interface TransactionRepository extends Repository<TransactionEntity, UUID> {

	/** Insert or update. Returns the saved instance (use it, not the argument). */
	TransactionEntity save(TransactionEntity entity);

	/** SELECT ... WHERE id = ? AND user_id = ? */
	Optional<TransactionEntity> findByIdAndUserId(UUID id, UUID userId);

	/**
	 * A user's transactions with from <= occurredAt < to (half-open range), one page at a time.
	 * <p>
	 * SELECT ... WHERE user_id = ? AND occurred_at >= ? AND occurred_at < ? + LIMIT/OFFSET from pageable
	 */
	Page<TransactionEntity> findByUserIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
			UUID userId, OffsetDateTime from, OffsetDateTime to, Pageable pageable);

	/** Deletes an entity already loaded via findByIdAndUserId (so ownership is checked first). */
	void delete(TransactionEntity entity);

}
