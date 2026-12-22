package com.expensetracker.common.error;

import java.util.List;

/**
 * Consistent error response body for every endpoint.
 * <p>
 * TODO: decide fields (e.g. RFC 9457 ProblemDetail vs custom), add a global exception handler.
 */
public record ApiError(String code, String message, List<FieldError> fieldErrors) {

	public record FieldError(String field, String reason) {
	}
	
}
