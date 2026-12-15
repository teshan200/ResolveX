package com.resolvex.feedback.submission;

import java.util.List;

/** What a customer's phone sends when it submits a form (the "payload" part of the multipart request). */
public final class SubmissionRequests {

	private SubmissionRequests() {
	}

	/**
	 * The form version the customer saw and their answers. Unanswered optional questions are left out.
	 */
	public record Payload(String versionId, List<Answer> answers) {
	}

	/**
	 * One answer. {@code type} must match the question's type. {@code value} depends on it: a number for a rating, text
	 * for text, choice and dropdown, a list of texts for tiles, an object {@code {name, contact}} for contact details.
	 */
	public record Answer(String questionId, String type, Object value) {
	}

}
