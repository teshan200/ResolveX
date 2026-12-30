package com.resolvex.feedback.triage;

import java.util.List;

/** Who a complaint of one branch can go to, as org-service describes it. Designation names only. */
public record RoutingHierarchy(List<Level> levels, boolean branchManagerFilled) {

	public record Level(int level, List<String> designations) {
	}

}
