package com.resolvex.feedback.form;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.resolvex.feedback.common.ApiException;

/**
 * The rules for a form's name and questions, in two levels.
 * <ul>
 * <li>{@link #checkDraft}: on every save. A draft may be unfinished (blank question text, a choice question
 * without options yet), but its shape and sizes must be valid.</li>
 * <li>{@link #checkPublishable}: before publishing. Everything a customer will see must be complete.</li>
 * </ul>
 * Errors are keyed by field: {@code name}, {@code questions}, {@code questions[2].text},
 * {@code questions[2].options}, ...
 */
public final class QuestionRules {

	public static final int MAX_NAME_LENGTH = 120;

	public static final int MAX_QUESTIONS = 50;

	public static final int MAX_ID_LENGTH = 40;

	public static final int MAX_TEXT_LENGTH = 300;

	public static final int MAX_OPTIONS = 20;

	public static final int MAX_OPTION_LENGTH = 100;

	public static final int MIN_OPTIONS_TO_PUBLISH = 2;

	private QuestionRules() {
	}

	/** Throws a 400 with field errors if the draft's shape or sizes are invalid. */
	public static void checkDraft(String name, List<FormQuestion> questions) {
		Map<String, String> errors = new LinkedHashMap<>();
		checkName(name, errors);
		if (questions == null) {
			errors.put("questions", "Questions are required");
		}
		else if (questions.size() > MAX_QUESTIONS) {
			errors.put("questions", "A form can have at most " + MAX_QUESTIONS + " questions");
		}
		else {
			Set<String> ids = new HashSet<>();
			for (int i = 0; i < questions.size(); i++) {
				checkShape(i, questions.get(i), ids, errors);
			}
		}
		throwIfAny("Please fix the highlighted questions", errors);
	}

	/** Throws a 400 unless the form has its feedback question, once and required. */
	public static void checkFeedback(List<FormQuestion> questions) {
		List<FormQuestion> feedback = questions.stream().filter(QuestionRules::isFeedback).toList();
		if (feedback.size() != 1 || !feedback.get(0).required()) {
			String message = "Every form needs one required feedback question";
			throw ApiException.badRequest(message, Map.of("questions", message));
		}
	}

	static boolean isFeedback(FormQuestion question) {
		return question != null && QuestionType.FEEDBACK.wire().equals(question.type());
	}

	/** Throws a 400 with field errors if the form is not ready to go live. Includes every draft rule. */
	public static void checkPublishable(String name, List<FormQuestion> questions) {
		checkDraft(name, questions);
		Map<String, String> errors = new LinkedHashMap<>();
		boolean answerable = false;
		for (int i = 0; i < questions.size(); i++) {
			FormQuestion question = questions.get(i);
			QuestionType type = QuestionType.fromWire(question.type()).orElseThrow();
			if (type != QuestionType.SECTION) {
				answerable = true;
			}
			if (isBlank(question.text())) {
				errors.put(field(i, "text"), "Enter the question text");
			}
			if (type.hasOptions()) {
				checkOptionsComplete(i, question.options(), errors);
			}
		}
		if (!answerable) {
			errors.putIfAbsent("questions", "Add at least one question before publishing");
		}
		throwIfAny("This form is not ready to publish", errors);
	}

	private static void checkName(String name, Map<String, String> errors) {
		if (isBlank(name)) {
			errors.put("name", "Enter a form name");
		}
		else if (name.strip().length() > MAX_NAME_LENGTH) {
			errors.put("name", "Use at most " + MAX_NAME_LENGTH + " characters");
		}
	}

	private static void checkShape(int i, FormQuestion question, Set<String> ids, Map<String, String> errors) {
		if (question == null) {
			errors.put(field(i, null), "This question is empty");
			return;
		}
		if (isBlank(question.id()) || question.id().length() > MAX_ID_LENGTH) {
			errors.put(field(i, "id"), "Each question needs an id of at most " + MAX_ID_LENGTH + " characters");
		}
		else if (!ids.add(question.id())) {
			errors.put(field(i, "id"), "Two questions have the same id");
		}
		Optional<QuestionType> type = QuestionType.fromWire(question.type());
		if (type.isEmpty()) {
			errors.put(field(i, "type"), "Unknown question type");
			return;
		}
		if (question.text() != null && question.text().length() > MAX_TEXT_LENGTH) {
			errors.put(field(i, "text"), "Use at most " + MAX_TEXT_LENGTH + " characters");
		}
		if (type.get() == QuestionType.SECTION && question.required()) {
			errors.put(field(i, "required"), "A section break cannot be required");
		}
		List<String> options = question.options();
		if (!type.get().hasOptions()) {
			if (!options.isEmpty()) {
				errors.put(field(i, "options"), "This question type has no options");
			}
			return;
		}
		if (options.size() > MAX_OPTIONS) {
			errors.put(field(i, "options"), "Use at most " + MAX_OPTIONS + " options");
			return;
		}
		for (String option : options) {
			if (option == null || option.length() > MAX_OPTION_LENGTH) {
				errors.put(field(i, "options"), "Each option can have at most " + MAX_OPTION_LENGTH + " characters");
				return;
			}
		}
	}

	private static void checkOptionsComplete(int i, List<String> options, Map<String, String> errors) {
		Set<String> seen = new HashSet<>();
		for (String option : options) {
			if (isBlank(option)) {
				errors.put(field(i, "options"), "Fill in or remove the empty option");
				return;
			}
			if (!seen.add(option.strip().toLowerCase(Locale.ROOT))) {
				errors.put(field(i, "options"), "Two options have the same text");
				return;
			}
		}
		if (options.size() < MIN_OPTIONS_TO_PUBLISH) {
			errors.put(field(i, "options"), "Add at least " + MIN_OPTIONS_TO_PUBLISH + " options");
		}
	}

	private static String field(int index, String name) {
		return "questions[" + index + "]" + ((name != null) ? "." + name : "");
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	private static void throwIfAny(String message, Map<String, String> errors) {
		if (!errors.isEmpty()) {
			throw ApiException.badRequest(message, errors);
		}
	}

}
