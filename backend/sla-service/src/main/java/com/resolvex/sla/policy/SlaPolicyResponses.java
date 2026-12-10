package com.resolvex.sla.policy;

import java.util.List;

/** What the policy endpoints answer. */
public final class SlaPolicyResponses {

	private SlaPolicyResponses() {
	}

	public record PolicyView(Priority priority, int acknowledgeMinutes, int resolveMinutes, int warnAtPercent) {

		static PolicyView of(SlaPolicy policy) {
			return new PolicyView(policy.getPriority(), policy.getAcknowledgeMinutes(), policy.getResolveMinutes(),
					policy.getWarnAtPercent());
		}

	}

	/** All four priorities, most urgent first. */
	public record PolicySet(List<PolicyView> policies) {

	}

}
