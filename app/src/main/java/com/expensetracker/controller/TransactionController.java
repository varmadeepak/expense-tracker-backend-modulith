package com.expensetracker.controller;

import com.expensetracker.dto.PageResponse;
import com.expensetracker.dto.ChangeStatusRequest;
import com.expensetracker.dto.CreateTransactionRequest;
import com.expensetracker.dto.TransactionDto;
import com.expensetracker.service.TransactionService;
import com.expensetracker.dto.UpdateTransactionRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
class TransactionController {

	private final TransactionService transactionService;

	@PostMapping
	ResponseEntity<TransactionDto> create(@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody CreateTransactionRequest request) {
		TransactionDto created = transactionService.create(request, idempotencyKey);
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
	@PutMapping("/{id}/status")
	TransactionDto updateStatus(@PathVariable UUID id, @Valid @RequestBody ChangeStatusRequest request) {
		return transactionService.updateStatus(id, request);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@PathVariable UUID id) {
		transactionService.delete(id);
		return ResponseEntity.noContent().build();
	}
	@GetMapping
	PageResponse<TransactionDto> listTransactions(@RequestParam OffsetDateTime from,
			@RequestParam OffsetDateTime to,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return transactionService.listTransactions(from, to, page, size);
	}

}
