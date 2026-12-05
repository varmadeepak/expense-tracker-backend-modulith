package com.expensetracker.transaction.internal;

import com.expensetracker.transaction.api.CreateTransactionRequest;
import com.expensetracker.transaction.api.TransactionDto;
import com.expensetracker.transaction.api.TransactionService;
import com.expensetracker.transaction.api.UpdateTransactionRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
class TransactionController {

	private final TransactionService transactionService;

	@PostMapping
	ResponseEntity<TransactionDto> create(@Valid @RequestBody CreateTransactionRequest request) {
		TransactionDto created = transactionService.create(request);
		return ResponseEntity.created(URI.create("/api/transactions/" + created.id())).body(created);
	}

	@GetMapping("/{id}")
	TransactionDto get(@PathVariable UUID id) {
		return transactionService.get(id);
	}

	@PutMapping("/{id}")
	TransactionDto update(@PathVariable UUID id, @Valid @RequestBody UpdateTransactionRequest request) {
		return transactionService.update(id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable UUID id) {
		transactionService.delete(id);
		return ResponseEntity.noContent().build();
	}

}
