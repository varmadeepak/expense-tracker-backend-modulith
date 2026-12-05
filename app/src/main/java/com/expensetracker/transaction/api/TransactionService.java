package com.expensetracker.transaction.api;

import java.util.UUID;

/**
 * Public entry point of the transaction module, used by the REST controller and by other modules.
 * <p>
 * No method takes a userId: the implementation gets the owner from CurrentUser, so callers can never
 * act on someone else's data.
 */
public interface TransactionService {

	TransactionDto create(CreateTransactionRequest request);

	TransactionDto get(UUID id);

	TransactionDto update(UUID id, UpdateTransactionRequest request);

	void delete(UUID id);

}
