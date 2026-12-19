package com.resolvex.org.employee;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** The rules for an employee's own details. The messages are the ones the web form shows. */
final class EmployeeRules {

	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private EmployeeRules() {
	}

	/**
	 * Checks the details that are present (not null). When {@code requireAll} is true a missing name or email is also
	 * an error. Returns the problems by field name.
	 */
	static Map<String, String> check(String name, String email, boolean requireAll) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (name != null || requireAll) {
			if (name == null || name.isBlank()) {
				errors.put("name", "Enter the full name");
			}
			else if (name.trim().length() > 200) {
				errors.put("name", "The name is too long");
			}
		}
		if (email != null || requireAll) {
			if (email == null || !EMAIL.matcher(email.trim()).matches() || email.trim().length() > 255) {
				errors.put("email", "Enter a valid work email");
			}
		}
		return errors;
	}

	static String squash(String value) {
		return (value == null) ? null : value.trim().replaceAll("\\s+", " ");
	}

	/** "Ayesha Perera" gives "AP". */
	static String initials(String name) {
		StringBuilder letters = new StringBuilder();
		for (String part : name.trim().split("\\s+")) {
			if (!part.isEmpty() && letters.length() < 2) {
				letters.append(Character.toUpperCase(part.charAt(0)));
			}
		}
		return letters.toString();
	}

}
