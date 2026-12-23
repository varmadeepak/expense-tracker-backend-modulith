package com.expensetracker.exception;

import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Maps exceptions to the shared ApiError format.
 * <p>
 * Each handler is chosen by the type of the exception thrown; the method names don't matter.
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
		return new ApiError("VALIDATION_FAILED", ex.getMessage(), fieldErrors);
	}

	@ExceptionHandler(NotFoundException.class)
	@ResponseStatus(HttpStatus.NOT_FOUND)
	ApiError notFound(NotFoundException ex) {
		return new ApiError("NOT_FOUND", ex.getMessage(), List.of());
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

	/**
	 * A path or query value could not be converted, e.g. /api/transactions/abc (not a UUID) or from=yesterday.
	 * The message names the parameter only, never Spring's internal text or the raw value.
	 */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError invalidParameter(MethodArgumentTypeMismatchException ex) {
		return new ApiError("VALIDATION_FAILED", "Invalid value for '" + ex.getName() + "'", List.of());
	}

	/** A required header is missing, e.g. Idempotency-Key on create. */
	@ExceptionHandler(MissingRequestHeaderException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError missingHeader(MissingRequestHeaderException ex) {
		return new ApiError("VALIDATION_FAILED", "Missing required header '" + ex.getHeaderName() + "'", List.of());
	}

	/** A required query parameter is missing, e.g. month on a report. */
	@ExceptionHandler(MissingServletRequestParameterException.class)
	@ResponseStatus(HttpStatus.BAD_REQUEST)
	ApiError missingParameter(MissingServletRequestParameterException ex) {
		return new ApiError("VALIDATION_FAILED", "Missing required parameter '" + ex.getParameterName() + "'", List.of());
	}

	/** The request conflicts with existing data, e.g. an Idempotency-Key reused with a different request. The exception carries its own code. */
	@ExceptionHandler(ConflictException.class)
	@ResponseStatus(HttpStatus.CONFLICT)
	ApiError conflict(ConflictException ex) {
		return new ApiError(ex.getCode(), ex.getMessage(), List.of());
	}

}
