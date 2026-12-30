package com.resolvex.org.routing;

import java.util.List;

/**
 * Who a complaint of one branch can be routed to: the company's levels, lowest first, with the Branch Manager on
 * top. Designation names only, never people. {@code levels} has the shape ai-service takes.
 *
 * @param branchManagerFilled false while the branch has no active Branch Manager; the level is listed all the same
 */
public record RoutingHierarchy(List<Level> levels, boolean branchManagerFilled) {

	public record Level(int level, List<String> designations) {
	}

}
