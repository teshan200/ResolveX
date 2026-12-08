package com.resolvex.feedback.form;

import java.util.List;

/**
 * One question of a form version, exactly as the form builder sends it. {@code type} is the wire value of a
 * {@link QuestionType}. {@code aiHint} marks answers the AI may use to suggest a ticket category. A missing
 * {@code required} or {@code aiHint} means false, and missing options mean none.
 */
public record FormQuestion(String id, String type, String text, Boolean required, Boolean aiHint,
		List<String> options) {

	public FormQuestion {
		required = Boolean.TRUE.equals(required);
		aiHint = Boolean.TRUE.equals(aiHint);
		options = (options == null) ? List.of() : List.copyOf(options);
	}

}
