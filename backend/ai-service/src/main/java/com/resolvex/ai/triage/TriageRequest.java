package com.resolvex.ai.triage;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * What the engine is asked about: the customer's words and the designations a complaint may go to. The Tenant Admin
 * is never offered; only a fixed rule can send a complaint there.
 */
public record TriageRequest(String text, List<RoutingLevel> levels) {

	public static final String TENANT_ADMIN = "Tenant Admin";

	/** The level every branch has above its own designations. */
	public static final String BRANCH_MANAGER = "Branch Manager";

	public TriageRequest {
		if (text == null || text.isBlank()) {
			throw new IllegalArgumentException("There is no text to read");
		}
		if (levels == null || levels.isEmpty()) {
			throw new IllegalArgumentException("A hierarchy is needed");
		}
		levels = List.copyOf(levels);

		Set<Integer> numbers = new HashSet<>();
		Set<String> names = new HashSet<>();
		for (RoutingLevel level : levels) {
			if (!numbers.add(level.level())) {
				throw new IllegalArgumentException("A level is listed twice");
			}
			for (String name : level.designations()) {
				if (name.equalsIgnoreCase(TENANT_ADMIN)) {
					throw new IllegalArgumentException("The Tenant Admin is not offered for routing");
				}
				if (!names.add(name.toLowerCase(Locale.ROOT))) {
					throw new IllegalArgumentException("A designation is listed twice");
				}
			}
		}
	}

}
