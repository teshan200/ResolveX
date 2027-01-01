package com.resolvex.ticket.org;

import java.util.List;

/** The levels of a branch that have staff, lowest first, with the Branch Manager on top. Designation names only. */
public record BranchHierarchy(List<Level> levels) {

	public record Level(int level, List<String> designations) {
	}

}
