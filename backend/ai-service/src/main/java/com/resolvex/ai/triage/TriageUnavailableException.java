package com.resolvex.ai.triage;

/** The model could not be reached or gave an answer that cannot be used. */
public class TriageUnavailableException extends RuntimeException {

	public TriageUnavailableException(String message) {
		super(message);
	}

	public TriageUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}

}
