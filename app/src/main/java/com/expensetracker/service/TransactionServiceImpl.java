package com.expensetracker.service;

import com.expensetracker.entity.CaptureSource;
import com.expensetracker.entity.TransactionEntity;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.exception.ValidationFailedException;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.security.CurrentUser;

import org.springframework.transaction.annotation.Transactional;

import com.expensetracker.dto.PageResponse;
import com.expensetracker.dto.CreateTransactionRequest;
import com.expensetracker.dto.TransactionDto;
import com.expensetracker.dto.UpdateTransactionRequest;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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

	private final CurrentUser currentUser;
	private final TransactionRepository transactionRepository;

	@Override
	public TransactionDto create(CreateTransactionRequest request) {
		TransactionEntity transactionEntity = TransactionEntity.builder()
		.id(UUID.randomUUID())
		.userId(currentUser.currentUserId().value())
		.captureSource(CaptureSource.MANUAL)
		.amount(request.amount())
		.currency(request.currency())
		.merchant(request.merchant())
		.categoryId(request.categoryId())
		.occurredAt(request.occurredAt())
		.status(TransactionStatus.PENDING)
		.paymentMethod(request.paymentMethod())
		.build();
		
		return toDto(transactionRepository.save(transactionEntity));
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
		applyUpdate(transactionEntity, request);
		// saveAndFlush so the DB-generated updatedAt is set before we build the response
		return toDto(transactionRepository.saveAndFlush(transactionEntity));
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

}
