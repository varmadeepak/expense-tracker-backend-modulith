package com.expensetracker.exception;

/** The request conflicts with existing data, e.g. an Idempotency-Key reused with a different request. Maps to 409. */
public class ConflictException extends RuntimeException {
	public ConflictException(String message) {
		super(message);
	}
}
