package com.expensetracker.exception;

/**
 * The request conflicts with the current state of the data, e.g. an Idempotency-Key reused with a different
 * request, or a status change that isn't allowed. Maps to 409.
 * <p>
 * The code is what clients should switch on (the message is for people).
 */
public class ConflictException extends RuntimeException {

	private final String code;

	public ConflictException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String getCode() {
		return code;
	}

}
