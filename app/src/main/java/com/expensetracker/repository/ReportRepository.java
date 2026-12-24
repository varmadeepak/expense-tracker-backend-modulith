package com.expensetracker.repository;

import com.expensetracker.entity.TransactionEntity;
import com.expensetracker.entity.TransactionStatus;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Read-only aggregate queries for reports (ADR 005). The database does the SUM, over NUMERIC, so nothing
 * is added in floating point and no rows are loaded into Java. Every query is scoped to a user, to live
 * rows, and to the half-open window {@code from <= occurredAt < to}.
 */
public interface ReportRepository extends Repository<TransactionEntity, UUID> {

	/**
	 * Sum and count per (currency, status), for the given statuses only.
	 * <p>
	 * JPQL, not SQL: it names the entity (TransactionEntity) and its Java fields (userId, occurredAt), not the
	 * table and columns. Each "as" alias must match a getter of {@link StatusTotal}.
	 */
	@Query("""
			SELECT t.currency AS currency, t.status AS status, SUM(t.amount) AS total, COUNT(t) AS count
			FROM TransactionEntity t
			WHERE t.userId = :userId
			  AND t.deletedAt IS NULL
			  AND t.status IN :statuses
			  AND t.occurredAt >= :from
			  AND t.occurredAt < :to
			GROUP BY t.currency, t.status
			""")
	List<StatusTotal> totalsByCurrencyAndStatus(@Param("userId") UUID userId,
			@Param("statuses") Collection<TransactionStatus> statuses,
			@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

	/**
	 * Sum and count of CONFIRMED transactions per (category, currency). A null category is its own group.
	 * Rows map to {@link CategoryTotal}.
	 */
	@Query("""
			SELECT t.categoryId AS categoryId, t.currency AS currency, SUM(t.amount) AS total, COUNT(t) AS count
			FROM TransactionEntity t
			WHERE t.userId = :userId
			  AND t.deletedAt IS NULL
			  AND t.status = com.expensetracker.entity.TransactionStatus.CONFIRMED
			  AND t.occurredAt >= :from
			  AND t.occurredAt < :to
			GROUP BY t.categoryId, t.currency
			""")
	List<CategoryTotal> confirmedTotalsByCategory(@Param("userId") UUID userId,
			@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

}
