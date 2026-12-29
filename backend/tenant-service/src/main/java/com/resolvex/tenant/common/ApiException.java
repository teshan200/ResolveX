package com.resolvex.tenant.common;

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

	/** A conflict that belongs to one field, for example an email that is already registered. */
	public static ApiException conflict(String message, String field) {
		return new ApiException(409, message, Map.of(field, message));
	}

	/** The company's trial or subscription no longer allows this. */
	public static ApiException paymentRequired(String message) {
		return new ApiException(402, message, Map.of());
	}

	public static ApiException forbidden(String message) {
		return new ApiException(403, message, Map.of());
	}

	public static ApiException notFound(String message) {
		return new ApiException(404, message, Map.of());
	}

	public static ApiException serviceUnavailable(String message) {
		return new ApiException(503, message, Map.of());
	}

	public int status() {
		return this.status;
	}

	public Map<String, String> errors() {
		return this.errors;
	}

}
