package com.expensetracker.common.error;

import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps exceptions to the shared ApiError format.
 * <p>
 * TODO (M1): not found (404), conflict (409).
 */
@RestControllerAdvice
class GlobalExceptionHandler {

	/**
	 * Input-shape validation: a {@code @Valid @RequestBody} failed its annotations (@NotNull, @Positive, ...).
	 * Spring throws this before the controller method runs, so the service never sees invalid input.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError validationFailed(MethodArgumentNotValidException ex) {
		List<ApiError.FieldError> fieldErrors = ex.getBindingResult()
				.getFieldErrors()
				.stream()
				.map(fe -> new ApiError.FieldError(fe.getField(), fe.getDefaultMessage()))
				.sorted(Comparator.comparing(ApiError.FieldError::field))
				.toList();
		return new ApiError("VALIDATION_FAILED", "Request validation failed", fieldErrors);
	}

	/**
	 * The body could not be turned into the request object at all: broken JSON, unknown enum value,
	 * unparseable date or number. This happens before validation, so there are no per-field errors.
	 */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError malformedRequest(HttpMessageNotReadableException ex) {
		return new ApiError("MALFORMED_REQUEST", "Request body is missing or not valid JSON for this endpoint", List.of());
	}

	/**
	 * Business-rule validation thrown by services (rules that need data or context, e.g. "category belongs
	 * to another user").
	 */
	@ExceptionHandler(ValidationFailedException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError businessRuleViolated(ValidationFailedException ex) {
		return new ApiError("VALIDATION_FAILED", ex.getMessage(), List.of());
	}

	@ExceptionHandler(UnsupportedOperationException.class)
	@ResponseStatus(HttpStatus.NOT_IMPLEMENTED)
	ApiError notImplemented(UnsupportedOperationException ex) {
		return new ApiError("NOT_IMPLEMENTED", ex.getMessage(), List.of());
	}

}
