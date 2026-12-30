package com.resolvex.ai.triage;

/**
 * The decision about one feedback, after the routing rules. For praise, nobody is assigned and there is no priority.
 *
 * @param assignedDesignation who gets the complaint
 * @param assignedLevel that designation's level, for escalation later
 * @param confidence how sure the engine was, from 0 to 1
 * @param needsReview whether a person should check the decision, because the engine was unsure
 */
public record Triage(Sentiment sentiment, String assignedDesignation, Integer assignedLevel,
		String accusedDesignation, boolean againstBranchManager, Priority priority, double confidence,
		boolean needsReview) {
}
