package com.resolvex.feedback.form;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One question of a form version, exactly as the form builder sends it. {@code type} is the wire value of a
 * {@link QuestionType}. A missing {@code required} means false, and missing options mean none. Unknown properties are
 * ignored, so versions saved with a field that has since been dropped can still be read.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FormQuestion(String id, String type, String text, Boolean required, List<String> options) {

	public FormQuestion {
		required = Boolean.TRUE.equals(required);
		options = (options == null) ? List.of() : List.copyOf(options);
	}

}
