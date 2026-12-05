package com.expensetracker.transaction.internal;

import com.expensetracker.transaction.api.CreateTransactionRequest;
import com.expensetracker.transaction.api.TransactionDto;
import com.expensetracker.transaction.api.TransactionService;
import com.expensetracker.transaction.api.UpdateTransactionRequest;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * TODO (M1): inject CurrentUser and a repository; every query filters by the current user's id.
 */
@Service
class TransactionServiceImpl implements TransactionService {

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

}
