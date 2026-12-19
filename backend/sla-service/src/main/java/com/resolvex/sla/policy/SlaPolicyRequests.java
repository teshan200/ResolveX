package com.resolvex.sla.policy;

import java.util.List;

/** Bodies of the policy endpoints. */
public final class SlaPolicyRequests {

	private SlaPolicyRequests() {
	}

	/** One priority's new targets. Boxed numbers, so a missing value is reported instead of becoming 0. */
	public record PolicyInput(Priority priority, Integer acknowledgeMinutes, Integer resolveMinutes,
			Integer warnAtPercent) {

	}

	/** The whole set: every priority exactly once. */
	public record Save(List<PolicyInput> policies) {

	}

}
