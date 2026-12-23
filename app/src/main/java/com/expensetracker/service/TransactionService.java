package com.expensetracker.service;

import com.expensetracker.dto.ChangeStatusRequest;
import com.expensetracker.dto.CreateTransactionRequest;
import com.expensetracker.dto.PageResponse;
import com.expensetracker.dto.TransactionDto;
import com.expensetracker.dto.UpdateTransactionRequest;

import jakarta.validation.Valid;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Transaction business operations, used by the REST controller.
 * <p>
 * No method takes a userId: the implementation gets the owner from CurrentUser, so callers can never
 * act on someone else's data.
 */
public interface TransactionService {

	/**
	 * Creates a transaction, idempotently: the same key with the same request returns the original
	 * transaction without creating a new one; the same key with a different request is a conflict.
	 *
	 * @param idempotencyKey client-chosen, 1 to 100 characters, scoped to the current user
	 */
	TransactionDto create(CreateTransactionRequest request, String idempotencyKey);

	TransactionDto get(UUID id);

	TransactionDto update(UUID id, UpdateTransactionRequest request);

	void delete(UUID id);

	/**
	 * The current user's transactions with {@code from <= occurredAt < to}, newest first.
	 *
	 * @param page zero-based page index
	 * @param size page size, 1 to 100
	 */
	PageResponse<TransactionDto> listTransactions(OffsetDateTime from, OffsetDateTime to, int page, int size);

    TransactionDto updateStatus(UUID id, ChangeStatusRequest request);

}
