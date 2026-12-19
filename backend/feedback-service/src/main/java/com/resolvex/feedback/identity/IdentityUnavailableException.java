package com.resolvex.feedback.identity;

import org.springframework.security.core.AuthenticationException;

/** tenant-service could not be reached, so we cannot say who the caller is. Answered with 503, not 401. */
public class IdentityUnavailableException extends AuthenticationException {

	public IdentityUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
