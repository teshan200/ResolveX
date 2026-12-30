package com.resolvex.feedback.triage;

/** What ai-service decided. For praise, the assignment fields and the priority are empty. */
public record TriageResult(Sentiment sentiment, String assignedDesignation, Integer assignedLevel,
		String accusedDesignation, boolean againstBranchManager, Priority priority, Double confidence,
		boolean needsReview) {

}
