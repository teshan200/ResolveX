package com.resolvex.feedback.submission;

import java.util.List;

/** What a customer's phone sends when it submits a form (the "payload" part of the multipart request). */
public final class SubmissionRequests {

	private SubmissionRequests() {
	}

	/**
	 * The form version the customer saw and their answers. Unanswered optional questions are left out.
	 *
	 * @param website a field that is hidden on the page. A person never sees it, so never fills it; a script that
	 * fills in every field does. Anything in it means a bot.
	 * @param fillMillis how long the form was open before it was sent, measured by the customer's browser. People take
	 * a few seconds at least; a script sends at once.
	 * @param captchaToken the one-time answer from the "I am not a robot" widget (Cloudflare Turnstile)
	 */
	public record Payload(String versionId, List<Answer> answers, String website, Long fillMillis,
			String captchaToken) {
	}

	/**
	 * One answer. {@code type} must match the question's type. {@code value} depends on it: a number for a rating, text
	 * for text, choice and dropdown, a list of texts for tiles, an object {@code {name, contact}} for contact details.
	 */
	public record Answer(String questionId, String type, Object value) {
	}

}
