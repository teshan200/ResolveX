package com.resolvex.feedback.triage;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.submission.SubmissionAnswer;

import tools.jackson.databind.json.JsonMapper;

/**
 * Writes a submission as the text the model reads: each question with its answer, in the form's order. Contact
 * details and photos are never included.
 */
final class FeedbackText {

	/** ai-service takes no more than this. */
	static final int MAX_LENGTH = 5000;

	private FeedbackText() {
	}

	/** A rating of this many stars or fewer is unhappy. */
	static final int LOW_RATING = 3;

	/**
	 * The text for the model, and what the rules need to know about it.
	 *
	 * @param forStaff the same answers for the ticket: what the customer wrote comes first, without the question, so
	 * the title of the ticket starts with their own words
	 * @param comment whether the customer wrote something in their own words
	 * @param choices whether they picked any option, which tells the model what it was about
	 * @param rated whether they gave any star rating
	 * @param lowRating whether any rating is {@value #LOW_RATING} stars or fewer
	 */
	record Read(String text, String forStaff, boolean comment, boolean choices, boolean rated, boolean lowRating) {

		/** Stars and nothing else: there are no words for a model to read. */
		boolean onlyStars() {
			return this.rated && !this.comment && !this.choices;
		}

	}

	static Read of(List<FormQuestion> questions, List<SubmissionAnswer> answers, JsonMapper json) {
		Map<String, SubmissionAnswer> byQuestion = answers.stream()
			.collect(Collectors.toMap(SubmissionAnswer::getQuestionId, Function.identity()));
		StringBuilder text = new StringBuilder();
		StringBuilder ownWords = new StringBuilder();
		StringBuilder otherAnswers = new StringBuilder();
		boolean comment = false;
		boolean choices = false;
		boolean rated = false;
		boolean lowRating = false;
		for (FormQuestion question : questions) {
			SubmissionAnswer answer = byQuestion.get(question.id());
			if (answer == null) {
				continue;
			}
			String type = answer.getQuestionType();
			if ("contact".equals(type) || "photo".equals(type)) {
				continue;
			}
			Object value = json.readValue(answer.getValue(), Object.class);
			String written = (value instanceof List<?> list)
					? list.stream().map(String::valueOf).collect(Collectors.joining(", ")) : String.valueOf(value);
			if ("rating".equals(type)) {
				written = written + " out of 5 stars";
				rated = true;
				lowRating = lowRating || (value instanceof Number stars && stars.intValue() <= LOW_RATING);
			}
			else if ("text".equals(type) || "feedback".equals(type)) {
				comment = true;
			}
			else {
				choices = true;
			}
			String line = question.text() + ": " + written + '\n';
			text.append(line);
			if ("feedback".equals(type)) {
				ownWords.append(written).append('\n');
			}
			else {
				otherAnswers.append(line);
			}
		}
		return new Read(shorten(text), shorten(ownWords.append(otherAnswers)), comment, choices, rated, lowRating);
	}

	private static String shorten(StringBuilder text) {
		return (text.length() > MAX_LENGTH) ? text.substring(0, MAX_LENGTH) : text.toString().strip();
	}

}
