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

	/** Sum and count per (currency, status), for the given statuses only. */
	@Query("""
			select t.currency as currency, t.status as status, sum(t.amount) as total, count(t) as count
			from TransactionEntity t
			where t.userId = :userId
			  and t.deletedAt is null
			  and t.status in :statuses
			  and t.occurredAt >= :from and t.occurredAt < :to
			group by t.currency, t.status
			""")
	List<StatusTotal> totalsByCurrencyAndStatus(@Param("userId") UUID userId,
			@Param("statuses") Collection<TransactionStatus> statuses,
			@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

	/** Sum and count of CONFIRMED transactions per (category, currency). A null category is its own group. */
	@Query("""
			select t.categoryId as categoryId, t.currency as currency, sum(t.amount) as total, count(t) as count
			from TransactionEntity t
			where t.userId = :userId
			  and t.deletedAt is null
			  and t.status = com.expensetracker.entity.TransactionStatus.CONFIRMED
			  and t.occurredAt >= :from and t.occurredAt < :to
			group by t.categoryId, t.currency
			""")
	List<CategoryTotal> confirmedTotalsByCategory(@Param("userId") UUID userId,
			@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

}
