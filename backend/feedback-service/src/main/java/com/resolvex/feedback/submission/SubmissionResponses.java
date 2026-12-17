package com.resolvex.feedback.submission;

/** What a customer gets back after submitting. */
public final class SubmissionResponses {

	private SubmissionResponses() {
	}

	/** The code the customer keeps to follow their case, for example {@code RX-7K4M9Q2X}. */
	public record Receipt(String trackingId) {
	}

}
