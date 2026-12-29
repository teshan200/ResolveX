package com.resolvex.feedback.submission;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.resolvex.feedback.common.ApiException;
import com.resolvex.feedback.form.FormQuestion;
import com.resolvex.feedback.form.QuestionType;
import com.resolvex.feedback.submission.SubmissionRequests.Answer;

/**
 * Checks a customer's answers against the questions of the form version they saw. Nothing the browser says is
 * trusted: the question ids, types, required questions, options and sizes are all checked here again.
 *
 * <p>
 * Errors are keyed by question id (for example {@code q2}), so the form can show each message under its question. Problems
 * with the answers as a whole use the key {@code answers}.
 *
 * <p>
 * An answer that is empty (blank text, no tiles chosen, an empty contact) counts as not answered, the same as leaving
 * the question out. Only a required question then complains.
 */
final class AnswerRules {

	static final int MAX_TEXT_LENGTH = 1000;

	static final int MAX_CONTACT_NAME_LENGTH = 80;

	static final int MAX_CONTACT_LENGTH = 254;

	/** The same rule the customer app uses for a phone number. */
	private static final Pattern PHONE = Pattern.compile("^\\+?[\\d\\s()-]{7,20}$");

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	/** An answer that passed every check, with its value in the form that is stored. */
	record Checked(String questionId, String type, Object value) {
	}

	private AnswerRules() {
	}

	/**
	 * Returns the answers ready to store, or throws a 400 whose {@code errors} say what to fix.
	 *
	 * @param photoParts the ids of the questions that came with an uploaded photo. A photo question counts as answered
	 * when its photo was uploaded; the answer entry the browser sends alongside (the file name) is not used.
	 */
	static List<Checked> check(List<FormQuestion> questions, List<Answer> answers, Set<String> photoParts) {
		Map<String, String> errors = new LinkedHashMap<>();
		Map<String, FormQuestion> byId = new HashMap<>();
		for (FormQuestion question : questions) {
			byId.put(question.id(), question);
		}

		List<Checked> checked = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (Answer answer : (answers == null) ? List.<Answer>of() : answers) {
			if (answer == null || answer.questionId() == null) {
				errors.putIfAbsent("answers", "Each answer needs a question id");
				continue;
			}
			FormQuestion question = byId.get(answer.questionId());
			if (question == null || QuestionType.fromWire(question.type()).orElse(QuestionType.SECTION) == QuestionType.SECTION) {
				errors.putIfAbsent("answers", "This form has no question " + shorten(answer.questionId()));
				continue;
			}
			if (!seen.add(question.id())) {
				errors.put(question.id(), "This question was answered twice");
				continue;
			}
			QuestionType type = QuestionType.fromWire(question.type()).orElseThrow();
			if (!type.wire().equals(answer.type())) {
				errors.put(question.id(), "The answer does not match the question type");
				continue;
			}
			Outcome outcome = check(question, type, answer.value(), photoParts.contains(question.id()));
			if (outcome.error() != null) {
				errors.put(question.id(), outcome.error());
			}
			else if (!outcome.blank()) {
				checked.add(new Checked(question.id(), type.wire(), outcome.value()));
			}
		}

		// A photo that came without an answer entry still answers its question; one for a question that takes no photo
		// is refused.
		for (String questionId : photoParts) {
			FormQuestion question = byId.get(questionId);
			if (question == null || !QuestionType.PHOTO.wire().equals(question.type())) {
				errors.put("file:" + shorten(questionId), "This question does not take a photo");
			}
			else if (seen.add(questionId)) {
				checked.add(new Checked(questionId, QuestionType.PHOTO.wire(), null));
			}
		}

		Set<String> answered = new HashSet<>();
		checked.forEach((answer) -> answered.add(answer.questionId()));
		for (FormQuestion question : questions) {
			boolean section = QuestionType.fromWire(question.type()).orElse(QuestionType.SECTION) == QuestionType.SECTION;
			if (!section && question.required() && !answered.contains(question.id())) {
				errors.putIfAbsent(question.id(), requiredMessage(question.type()));
			}
		}
		if (errors.isEmpty() && checked.isEmpty()) {
			errors.put("answers", "Answer at least one question");
		}
		if (!errors.isEmpty()) {
			throw ApiException.badRequest("Please fix the highlighted answers", errors);
		}
		return checked;
	}

	private record Outcome(Object value, String error, boolean blank) {

		static Outcome of(Object value) {
			return new Outcome(value, null, false);
		}

		static Outcome error(String message) {
			return new Outcome(null, message, false);
		}

		static Outcome empty() {
			return new Outcome(null, null, true);
		}

	}

	private static Outcome check(FormQuestion question, QuestionType type, Object value, boolean hasPhoto) {
		return switch (type) {
			case RATING -> rating(value);
			case TEXT, FEEDBACK -> text(value);
			case CHOICE, DROPDOWN -> choice(question, value);
			case TILES -> tiles(question, value);
			case CONTACT -> contact(question, value);
			// The photo itself is checked on its own. Here it only has to have been uploaded.
			case PHOTO -> hasPhoto ? Outcome.of(null) : Outcome.error(requiredMessage("photo"));
			case SECTION -> Outcome.error("This is a section break, not a question");
		};
	}

	/** A whole number from 1 to 5 stars. */
	private static Outcome rating(Object value) {
		if (value == null) {
			return Outcome.empty();
		}
		if (value instanceof Number number && number.doubleValue() == Math.rint(number.doubleValue())) {
			int stars = number.intValue();
			if (stars == 0) {
				return Outcome.empty();
			}
			if (stars >= 1 && stars <= 5) {
				return Outcome.of(stars);
			}
		}
		return Outcome.error("Choose a rating from 1 to 5");
	}

	private static Outcome text(Object value) {
		if (value == null) {
			return Outcome.empty();
		}
		if (!(value instanceof String string)) {
			return Outcome.error("Answer with text");
		}
		String text = string.strip();
		if (text.isEmpty()) {
			return Outcome.empty();
		}
		if (text.length() > MAX_TEXT_LENGTH) {
			return Outcome.error("Use " + MAX_TEXT_LENGTH + " characters or fewer");
		}
		return Outcome.of(text);
	}

	/** One of the options of the question, spelled exactly as in the form. */
	private static Outcome choice(FormQuestion question, Object value) {
		if (value == null) {
			return Outcome.empty();
		}
		if (!(value instanceof String string)) {
			return Outcome.error("Choose one of the options");
		}
		if (string.isBlank()) {
			return Outcome.empty();
		}
		return question.options().contains(string) ? Outcome.of(string) : Outcome.error("Choose one of the options");
	}

	/** One or more different options of the question. */
	private static Outcome tiles(FormQuestion question, Object value) {
		if (value == null) {
			return Outcome.empty();
		}
		if (!(value instanceof List<?> list)) {
			return Outcome.error("Choose from the options");
		}
		if (list.isEmpty()) {
			return Outcome.empty();
		}
		List<String> chosen = new ArrayList<>();
		for (Object item : list) {
			if (!(item instanceof String option) || !question.options().contains(option) || chosen.contains(option)) {
				return Outcome.error("Choose from the options");
			}
			chosen.add(option);
		}
		return Outcome.of(chosen);
	}

	/** A name (optional) and a phone number or email address. */
	private static Outcome contact(FormQuestion question, Object value) {
		if (value == null) {
			return Outcome.empty();
		}
		if (!(value instanceof Map<?, ?> map)) {
			return Outcome.error("Add your name and a phone number or email");
		}
		Object rawName = map.get("name");
		Object rawContact = map.get("contact");
		if ((rawName != null && !(rawName instanceof String)) || (rawContact != null && !(rawContact instanceof String))) {
			return Outcome.error("Add your name and a phone number or email");
		}
		String name = (rawName == null) ? "" : ((String) rawName).strip();
		String contact = (rawContact == null) ? "" : ((String) rawContact).strip();
		if (name.isEmpty() && contact.isEmpty()) {
			return Outcome.empty();
		}
		if (name.length() > MAX_CONTACT_NAME_LENGTH) {
			return Outcome.error("Use " + MAX_CONTACT_NAME_LENGTH + " characters or fewer for the name");
		}
		if (contact.isEmpty() && question.required()) {
			// A name alone is not a way to reach the customer.
			return Outcome.error(requiredMessage("contact"));
		}
		if (!contact.isEmpty() && !isValidContact(contact)) {
			return Outcome.error("Enter a valid phone number or email address");
		}
		Map<String, String> normalized = new LinkedHashMap<>();
		normalized.put("name", name);
		normalized.put("contact", contact);
		return Outcome.of(normalized);
	}

	private static boolean isValidContact(String contact) {
		return contact.length() <= MAX_CONTACT_LENGTH && (EMAIL.matcher(contact).matches() || PHONE.matcher(contact).matches());
	}

	private static String requiredMessage(String type) {
		return switch (type) {
			case "rating" -> "Please choose a rating";
			case "choice", "dropdown" -> "Please choose an option";
			case "tiles" -> "Select at least one option";
			case "photo" -> "Please add a photo";
			case "contact" -> "Please add a phone number or email";
			default -> "Please answer this question";
		};
	}

	/** Keeps a made-up question id from filling the response with a long string. */
	private static String shorten(String id) {
		return (id.length() > 40) ? id.substring(0, 40) + "..." : id;
	}

}
