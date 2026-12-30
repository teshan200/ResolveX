package com.resolvex.feedback.triage;

/** A submission could not be classified now. It stays PENDING and is tried again later. */
public class TriageUnavailableException extends RuntimeException {

	public TriageUnavailableException(String message) {
		super(message);
	}

	public TriageUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
