package com.expensetracker.service;

import com.expensetracker.entity.CaptureSource;
import com.expensetracker.entity.PaymentMethod;
import com.expensetracker.entity.TransactionEntity;
import com.expensetracker.entity.TransactionStatus;
import com.expensetracker.exception.ValidationFailedException;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.security.CurrentUser;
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
		throw new UnsupportedOperationException("create transaction is not implemented yet");
	}

	@Override
	public TransactionDto get(UUID id) {
		
		throw new UnsupportedOperationException("get transaction is not implemented yet");
	}

	@Override
	public TransactionDto update(UUID id, UpdateTransactionRequest request) {
		throw new UnsupportedOperationException("update transaction is not implemented yet");
	}

	@Override
	public void delete(UUID id) {
		throw new UnsupportedOperationException("delete transaction is not implemented yet");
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
