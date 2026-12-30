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

	static String of(List<FormQuestion> questions, List<SubmissionAnswer> answers, JsonMapper json) {
		Map<String, SubmissionAnswer> byQuestion = answers.stream()
			.collect(Collectors.toMap(SubmissionAnswer::getQuestionId, Function.identity()));
		StringBuilder text = new StringBuilder();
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
			}
			text.append(question.text()).append(": ").append(written).append('\n');
		}
		return (text.length() > MAX_LENGTH) ? text.substring(0, MAX_LENGTH) : text.toString().strip();
	}

}
