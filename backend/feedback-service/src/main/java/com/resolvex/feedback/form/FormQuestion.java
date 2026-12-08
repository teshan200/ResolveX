package com.resolvex.feedback.form;

import java.util.List;

/**
 * One question of a form version, exactly as the form builder sends it. {@code type} is the wire value of a
 * {@link QuestionType}. {@code aiHint} marks answers the AI may use to suggest a ticket category.
 */
public record FormQuestion(String id, String type, String text, boolean required, boolean aiHint,
		List<String> options) {

	public FormQuestion {
		options = (options == null) ? List.of() : List.copyOf(options);
	}

}
