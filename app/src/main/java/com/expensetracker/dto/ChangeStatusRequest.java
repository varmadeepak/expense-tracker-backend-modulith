package com.expensetracker.dto;

import com.expensetracker.entity.TransactionStatus;

import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/transactions/{id}/status. */
public record ChangeStatusRequest(@NotNull TransactionStatus status) {
}


