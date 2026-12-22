package com.expensetracker.entity;

/** Allowed transitions are enforced by the state machine (M3). */
public enum TransactionStatus {
	PENDING, CONFIRMED, REVERSED, IGNORED
}
