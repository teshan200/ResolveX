package com.resolvex.feedback.submission;

import com.fasterxml.jackson.annotation.JsonInclude;

/** What a customer gets back after submitting. */
public final class SubmissionResponses {

	private SubmissionResponses() {
	}

	/**
	 * The code the customer keeps to follow their complaint, for example {@code RX-7K4M9Q2X}. It is left out for
	 * praise: there is nothing to follow, and the customer is only thanked.
	 */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record Receipt(String trackingId) {
	}

}
