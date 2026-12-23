package com.expensetracker.service;

import com.expensetracker.entity.CaptureSource;
import com.expensetracker.entity.TransactionEntity;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.exception.ConflictException;
import com.expensetracker.exception.ValidationFailedException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.security.CurrentUser;

import org.springframework.transaction.annotation.Transactional;

import com.expensetracker.dto.PageResponse;
import com.expensetracker.dto.ChangeStatusRequest;
import com.expensetracker.dto.CreateTransactionRequest;
import com.expensetracker.dto.TransactionDto;
import com.expensetracker.dto.UpdateTransactionRequest;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import com.expensetracker.exception.NotFoundException;

/**
 * Transaction business logic. Every query filters by currentUser.currentUserId().
 */
@Service
@RequiredArgsConstructor
class TransactionServiceImpl implements TransactionService {

	/** Upper bound for list page size, so one request can't pull an unbounded number of rows. */
	static final int MAX_PAGE_SIZE = 100;

	/** Matches the idempotency_key column (VARCHAR(100)). */
	static final int MAX_IDEMPOTENCY_KEY_LENGTH = 100;

	private final CurrentUser currentUser;
	private final TransactionRepository transactionRepository;
	private final CategoryRepository categoryRepository;

	/**
	 * Deliberately NOT @Transactional. If two requests race with the same key, the loser's insert hits the
	 * unique index and its transaction is aborted by Postgres. Here save runs in its own short transaction,
	 * so we can catch the failure and then look up the winner's row in a fresh transaction.
	 */
	@Override
	public TransactionDto create(CreateTransactionRequest request, String idempotencyKey) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
			throw new ValidationFailedException(
					"'Idempotency-Key' must be 1 to " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters");
		}
		UUID userId = currentUser.currentUserId().value();
		String requestHash = CreateRequestHasher.hash(request);

		// Fast path: the key was already used (a retry).
		Optional<TransactionEntity> existing = transactionRepository
				.findByUserIdAndIdempotencyKeyAndDeletedAtIsNull(userId, idempotencyKey);
		if (existing.isPresent()) {
			return replayOrConflict(existing.get(), requestHash);
		}

		requireOwnCategory(userId, request.categoryId());

		TransactionEntity transactionEntity = TransactionEntity.builder()
		.id(UUID.randomUUID())
		.userId(userId)
		.captureSource(CaptureSource.MANUAL)
		.amount(request.amount())
		.currency(request.currency())
		.merchant(request.merchant())
		.categoryId(request.categoryId())
		.occurredAt(request.occurredAt())
		.status(TransactionStatus.PENDING)
		.paymentMethod(request.paymentMethod())
		.idempotencyKey(idempotencyKey)
		.requestHash(requestHash)
		.build();

		try {
			return toDto(transactionRepository.saveAndFlush(transactionEntity));
		}
		catch (DataIntegrityViolationException e) {
			// Another request with the same key won the race (the unique index rejected ours).
			// If there is no such row, it was some other constraint: rethrow the original error.
			return transactionRepository.findByUserIdAndIdempotencyKeyAndDeletedAtIsNull(userId, idempotencyKey)
					.map(winner -> replayOrConflict(winner, requestHash))
					.orElseThrow(() -> e);
		}
	}

	/** Same request as the original: return it. A different request under the same key: conflict. */
	private TransactionDto replayOrConflict(TransactionEntity original, String requestHash) {
		if (!original.getRequestHash().equals(requestHash)) {
			throw new ConflictException("IDEMPOTENCY_KEY_REUSED", "Idempotency-Key was already used with a different request");
		}
		return toDto(original);
	}

	@Override
	public TransactionDto get(UUID id) {
		return toDto(findOwnedOrThrow(id));
	}

	/** The one place that enforces ownership and soft delete for single-row lookups: missing, deleted or someone else's all give 404. */
	private TransactionEntity findOwnedOrThrow(UUID id) {
		return transactionRepository
				.findByIdAndUserIdAndDeletedAtIsNull(id, currentUser.currentUserId().value())
				.orElseThrow(() -> new NotFoundException("Transaction not found"));
	}

	@Override
	@Transactional
	public TransactionDto update(UUID id, UpdateTransactionRequest request) {
		TransactionEntity transactionEntity = findOwnedOrThrow(id);
		// Only check the category when it changes: a transaction may keep a category that was deleted later.
		if (!Objects.equals(request.categoryId(), transactionEntity.getCategoryId())) {
			requireOwnCategory(currentUser.currentUserId().value(), request.categoryId());
		}
		applyUpdate(transactionEntity, request);
		// saveAndFlush so the DB-generated updatedAt is set before we build the response
		return toDto(transactionRepository.saveAndFlush(transactionEntity));
	}

	/**
	 * A category on a transaction must be one of the caller's live categories. Missing, deleted and someone
	 * else's all give the same error, so a caller can't probe which ids exist. Null means "no category".
	 */
	private void requireOwnCategory(UUID userId, UUID categoryId) {
		if (categoryId != null
				&& categoryRepository.findByIdAndUserIdAndDeletedAtIsNull(categoryId, userId).isEmpty()) {
			throw new ValidationFailedException("Category not found");
		}
	}

	/** Copies the editable fields from the request. Never touches id, userId, status, captureSource or deletedAt. */
	private void applyUpdate(TransactionEntity transactionEntity, UpdateTransactionRequest request) {
		transactionEntity.setAmount(request.amount());
		transactionEntity.setCurrency(request.currency());
		transactionEntity.setMerchant(request.merchant());
		transactionEntity.setPaymentMethod(request.paymentMethod());
		transactionEntity.setCategoryId(request.categoryId());
		transactionEntity.setOccurredAt(request.occurredAt());
	}

	@Override
	@Transactional
	public void delete(UUID id) {
		TransactionEntity transactionEntity = findOwnedOrThrow(id);
		transactionEntity.setDeletedAt(OffsetDateTime.now());
	}

	/** The single place an entity becomes a DTO. Leaves out userId and idempotencyKey on purpose. */
	private static TransactionDto toDto(TransactionEntity entity) {
		return TransactionDto.builder()
			.id(entity.getId())
			.amount(entity.getAmount())
			.currency(entity.getCurrency())
			.occurredAt(entity.getOccurredAt())
			.merchant(entity.getMerchant())
			.paymentMethod(entity.getPaymentMethod())
			.captureSource(entity.getCaptureSource())
			.status(entity.getStatus())
			.categoryId(entity.getCategoryId())
			.createdAt(entity.getCreatedAt())
			.updatedAt(entity.getUpdatedAt())
			.build();
	}

	@Override
	public PageResponse<TransactionDto> listTransactions(OffsetDateTime from, OffsetDateTime to, int page, int size) {
		if (!from.isBefore(to)) {
			throw new ValidationFailedException("'from' must be before 'to'");
		}
		if (page < 0) {
			throw new ValidationFailedException("'page' must be 0 or greater");
		}
		if (size < 1 || size > MAX_PAGE_SIZE) {
			throw new ValidationFailedException("'size' must be between 1 and " + MAX_PAGE_SIZE);
		}

		// Newest first; id breaks ties so rows with the same occurredAt keep a stable order across pages.
		Sort newestFirst = Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id"));
		Pageable pageable = PageRequest.of(page, size, newestFirst);

		Page<TransactionEntity> result = transactionRepository.findByUserIdAndDeletedAtIsNullAndOccurredAtGreaterThanEqualAndOccurredAtLessThan(
				currentUser.currentUserId().value(), from, to, pageable);

		return PageResponse.<TransactionDto>builder()
			.items(result.map(TransactionServiceImpl::toDto).getContent())
			.page(result.getNumber())
			.size(result.getSize())
			.totalItems(result.getTotalElements())
			.totalPages(result.getTotalPages())
			.build();
	}

	@Override
	@Transactional
	public TransactionDto updateStatus(UUID id, ChangeStatusRequest request) {
		TransactionEntity transactionEntity = findOwnedOrThrow(id);

		if (!transactionEntity.getStatus().canMoveTo(request.status())) {
			throw new ConflictException("ILLEGAL_STATUS_TRANSITION", "Cannot change status from " + transactionEntity.getStatus() + " to " + request.status());
		}
		transactionEntity.setStatus(request.status());
		return toDto(transactionRepository.saveAndFlush(transactionEntity));
	}

}
