package com.resolvex.org.routing;

import java.util.List;

/**
 * Who a complaint of one branch can be routed to: the company's levels, lowest first, with the Branch Manager on
 * top. Designation names only, never people. ai-service takes this shape as it is.
 */
public record RoutingHierarchy(List<Level> levels) {

	public record Level(int level, List<String> designations) {
	}

}
