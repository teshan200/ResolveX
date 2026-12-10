package com.resolvex.sla.policy;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.resolvex.sla.common.ApiException;
import com.resolvex.sla.policy.SlaPolicyRequests.PolicyInput;

/**
 * What a saved set of policies must satisfy. Errors are keyed {@code "<Priority>.<field>"}, for example
 * {@code "High.resolveMinutes"}, so the screen can show each one under its input.
 */
final class SlaPolicyRules {

	static final int MIN_MINUTES = 1;

	static final int MAX_MINUTES = 30 * 24 * 60;

	static final int MIN_WARN_AT = 50;

	static final int MAX_WARN_AT = 95;

	private static final String MESSAGE = "Check the highlighted targets";

	private SlaPolicyRules() {
	}

	/** The inputs by priority, or a 400 naming everything that is wrong. */
	static Map<Priority, PolicyInput> check(List<PolicyInput> inputs) {
		Map<Priority, PolicyInput> byPriority = new EnumMap<>(Priority.class);
		boolean repeated = false;
		if (inputs != null) {
			for (PolicyInput input : inputs) {
				if (input == null || input.priority() == null || byPriority.put(input.priority(), input) != null) {
					repeated = true;
				}
			}
		}
		if (repeated || byPriority.size() != Priority.values().length) {
			String message = "Send each priority (Critical, High, Medium, Normal) exactly once";
			throw ApiException.badRequest(message, Map.of("policies", message));
		}

		Map<String, String> errors = new LinkedHashMap<>();
		byPriority.forEach((priority, input) -> {
			String row = priority.label() + ".";
			boolean acknowledgeOk = checkMinutes(errors, row + "acknowledgeMinutes", input.acknowledgeMinutes());
			boolean resolveOk = checkMinutes(errors, row + "resolveMinutes", input.resolveMinutes());
			if (acknowledgeOk && resolveOk && input.resolveMinutes() <= input.acknowledgeMinutes()) {
				errors.put(row + "resolveMinutes", "Resolve time must be longer than acknowledge time");
			}
			Integer warnAt = input.warnAtPercent();
			if (warnAt == null || warnAt < MIN_WARN_AT || warnAt > MAX_WARN_AT) {
				errors.put(row + "warnAtPercent",
						"Enter a value from " + MIN_WARN_AT + "% to " + MAX_WARN_AT + "%");
			}
		});
		if (!errors.isEmpty()) {
			throw ApiException.badRequest(MESSAGE, errors);
		}
		return byPriority;
	}

	private static boolean checkMinutes(Map<String, String> errors, String field, Integer minutes) {
		if (minutes == null) {
			errors.put(field, "Enter a time");
		}
		else if (minutes < MIN_MINUTES) {
			errors.put(field, "Must be at least 1 minute");
		}
		else if (minutes > MAX_MINUTES) {
			errors.put(field, "Must be 30 days or less");
		}
		else {
			return true;
		}
		return false;
	}

}
