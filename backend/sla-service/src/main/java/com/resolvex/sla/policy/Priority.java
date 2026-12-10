package com.resolvex.sla.policy;

import com.fasterxml.jackson.annotation.JsonValue;

/** Complaint priorities, most urgent first, each with the targets a new company starts with. */
public enum Priority {

	CRITICAL("Critical", 5, 30, 60),

	HIGH("High", 15, 45, 80),

	MEDIUM("Medium", 30, 120, 80),

	NORMAL("Normal", 60, 480, 90);

	private final String label;

	private final int defaultAcknowledgeMinutes;

	private final int defaultResolveMinutes;

	private final int defaultWarnAtPercent;

	Priority(String label, int acknowledgeMinutes, int resolveMinutes, int warnAtPercent) {
		this.label = label;
		this.defaultAcknowledgeMinutes = acknowledgeMinutes;
		this.defaultResolveMinutes = resolveMinutes;
		this.defaultWarnAtPercent = warnAtPercent;
	}

	@JsonValue
	public String label() {
		return this.label;
	}

	public int defaultAcknowledgeMinutes() {
		return this.defaultAcknowledgeMinutes;
	}

	public int defaultResolveMinutes() {
		return this.defaultResolveMinutes;
	}

	public int defaultWarnAtPercent() {
		return this.defaultWarnAtPercent;
	}

}
