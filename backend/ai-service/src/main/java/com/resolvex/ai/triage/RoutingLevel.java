package com.resolvex.ai.triage;

import java.util.List;

/**
 * One level of the company's own hierarchy, as far as routing needs it: a number (1 is the lowest) and the
 * designations on it. No people, names or contact details.
 */
public record RoutingLevel(int level, List<String> designations) {

	public RoutingLevel {
		if (level < 1) {
			throw new IllegalArgumentException("A level number starts at 1");
		}
		if (designations == null || designations.isEmpty()
				|| designations.stream().anyMatch((name) -> name == null || name.isBlank())) {
			throw new IllegalArgumentException("A level needs at least one named designation");
		}
		designations = designations.stream()
			.map((name) -> name.equalsIgnoreCase(TriageRequest.BRANCH_MANAGER) ? TriageRequest.BRANCH_MANAGER : name)
			.toList();
	}

}
