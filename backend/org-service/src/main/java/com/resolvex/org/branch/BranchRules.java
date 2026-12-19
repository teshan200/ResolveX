package com.resolvex.org.branch;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The rules for a branch, written once for adding and editing. The messages are the ones the web form shows.
 * The web form checks the same rules, but only these are trusted.
 */
final class BranchRules {

	private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ]{7,16}$");

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private BranchRules() {
	}

	/**
	 * Checks the details that are present (not null). When {@code requireAll} is true, a missing detail is also an
	 * error. Returns the problems by field name, empty when everything is fine.
	 */
	static Map<String, String> check(String name, String address, String phone, String email, boolean requireAll) {
		Map<String, String> errors = new LinkedHashMap<>();
		if (name != null || requireAll) {
			if (isBlank(name)) {
				errors.put("name", "Enter the branch name");
			}
			else if (name.trim().length() > 200) {
				errors.put("name", "The branch name is too long");
			}
		}
		if (address != null || requireAll) {
			if (isBlank(address)) {
				errors.put("address", "Enter the branch address");
			}
			else if (address.trim().length() > 300) {
				errors.put("address", "The branch address is too long");
			}
		}
		if (phone != null || requireAll) {
			if (isBlank(phone)) {
				errors.put("phone", "Enter a phone number");
			}
			else if (!PHONE.matcher(phone.trim()).matches()) {
				errors.put("phone", "Enter a valid phone number");
			}
		}
		if (email != null || requireAll) {
			if (isBlank(email)) {
				errors.put("email", "Enter the branch email");
			}
			else if (email.trim().length() > 255 || !EMAIL.matcher(email.trim()).matches()) {
				errors.put("email", "Enter a valid email");
			}
		}
		return errors;
	}

	/** Trims and collapses runs of whitespace. */
	static String squash(String value) {
		return (value == null) ? null : value.trim().replaceAll("\\s+", " ");
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
