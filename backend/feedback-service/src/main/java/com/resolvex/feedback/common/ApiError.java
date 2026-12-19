package com.resolvex.feedback.common;

import java.util.Map;

/**
 * The one error shape every service returns: a status, a short message safe to show to a user,
 * and field-level errors (empty when the error is not about specific fields).
 */
public record ApiError(int status, String message, Map<String, String> errors) {

	public static ApiError of(int status, String message) {
		return new ApiError(status, message, Map.of());
	}

}
