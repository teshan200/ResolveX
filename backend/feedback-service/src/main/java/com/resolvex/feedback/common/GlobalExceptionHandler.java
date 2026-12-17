package com.resolvex.feedback.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Turns every failure into an {@link ApiError}. Messages are written for the client; the real
 * cause of an unexpected error is logged here and never sent back.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
		Map<String, String> errors = new LinkedHashMap<>();
		ex.getBindingResult().getFieldErrors()
				.forEach((fieldError) -> errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage()));
		return ResponseEntity.badRequest().body(new ApiError(400, "Validation failed", errors));
	}

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ApiError> handleApi(ApiException ex) {
		return ResponseEntity.status(ex.status()).body(new ApiError(ex.status(), ex.getMessage(), ex.errors()));
	}

	/** A file or a whole upload bigger than the limits in application.yml (spring.servlet.multipart). */
	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ApiError> handleTooLarge(MaxUploadSizeExceededException ex) {
		return ResponseEntity.status(HttpStatus.CONTENT_TOO_LARGE)
			.body(ApiError.of(413, "The photo is too large. Use a file up to 10 MB."));
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex) {
		return ResponseEntity.badRequest().body(ApiError.of(400, "Malformed request body"));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiError> handleAny(Exception ex) {
		// Web errors raised by Spring itself (404, 405, 415, ...) already know their status.
		if (ex instanceof ErrorResponse errorResponse) {
			int status = errorResponse.getStatusCode().value();
			HttpStatus known = HttpStatus.resolve(status);
			String message = (known != null) ? known.getReasonPhrase() : "Request failed";
			return ResponseEntity.status(status).body(ApiError.of(status, message));
		}
		log.error("Unexpected error", ex);
		return ResponseEntity.status(500).body(ApiError.of(500, "Something went wrong"));
	}

}
