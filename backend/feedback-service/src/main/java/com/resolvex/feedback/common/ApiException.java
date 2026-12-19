package com.resolvex.feedback.common;

import java.util.Map;

/** An error we want the client to see, with the HTTP status and any field-level messages. */
public class ApiException extends RuntimeException {

	private final int status;

	private final Map<String, String> errors;

	private ApiException(int status, String message, Map<String, String> errors) {
		super(message);
		this.status = status;
		this.errors = errors;
	}

	public static ApiException badRequest(String message, Map<String, String> errors) {
		return new ApiException(400, message, errors);
	}

	public static ApiException notFound(String message) {
		return new ApiException(404, message, Map.of());
	}

	/** A conflict that belongs to one field, for example a form name that is already used. */
	public static ApiException conflict(String message, String field) {
		return new ApiException(409, message, Map.of(field, message));
	}

	public static ApiException serviceUnavailable(String message) {
		return new ApiException(503, message, Map.of());
	}

	/** Another service answered with its own status and field messages; they are passed on as they are. */
	public static ApiException of(int status, String message, Map<String, String> errors) {
		return new ApiException(status, message, errors);
	}

	public int status() {
		return this.status;
	}

	public Map<String, String> errors() {
		return this.errors;
	}

}
