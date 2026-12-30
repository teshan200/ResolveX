package com.resolvex.ai.triage;

/**
 * The engine's reading of one feedback. These are suggestions only: the routing rules decide who is assigned.
 *
 * @param sentiment praise or complaint
 * @param ownerDesignation who can deal with the problem; may be null for praise
 * @param accusedDesignation the designation of the person complained about, or null when nobody is
 * @param againstBranchManager whether the complaint is about the Branch Manager's own conduct
 * @param priority how urgent it is; may be null for praise. The suggestions are kept for praise too, in case
 *            the routing rules decide an unsure praise is a complaint
 * @param confidence how sure the engine is, from 0 to 1
 */
public record Assessment(Sentiment sentiment, String ownerDesignation, String accusedDesignation,
		boolean againstBranchManager, Priority priority, double confidence) {

	public Assessment {
		if (sentiment == null) {
			throw new IllegalArgumentException("A sentiment is needed");
		}
		if (!(confidence >= 0 && confidence <= 1)) {
			throw new IllegalArgumentException("Confidence is between 0 and 1");
		}
		if (sentiment == Sentiment.COMPLAINT && (ownerDesignation == null || priority == null)) {
			throw new IllegalArgumentException("A complaint needs a designation and a priority");
		}
	}

	public static Assessment praise(double confidence) {
		return new Assessment(Sentiment.PRAISE, null, null, false, null, confidence);
	}

}
