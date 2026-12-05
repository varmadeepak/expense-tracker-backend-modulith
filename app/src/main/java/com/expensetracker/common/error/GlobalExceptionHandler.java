package com.expensetracker.common.error;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps exceptions to the shared ApiError format.
 * <p>
 * TODO (M1): validation errors (field + reason), not found, conflict.
 */
@RestControllerAdvice
class GlobalExceptionHandler {

	@ExceptionHandler(UnsupportedOperationException.class)
	@ResponseStatus(HttpStatus.NOT_IMPLEMENTED)
	ApiError notImplemented(UnsupportedOperationException ex) {
		return new ApiError("NOT_IMPLEMENTED", ex.getMessage(), List.of());
	}

}
