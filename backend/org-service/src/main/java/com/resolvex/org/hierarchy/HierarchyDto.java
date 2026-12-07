package com.resolvex.org.hierarchy;

import java.util.List;
import java.util.Map;

/**
 * The hierarchy as the web app reads and sends it. Levels are listed from the top (Tenant Admin) down.
 * {@code employeeCounts} (designation name to number of employees) is only filled when reading.
 */
public record HierarchyDto(List<LevelDto> levels, List<String> unused, Map<String, Integer> employeeCounts) {

	/** {@code reserved} is true for Branch Manager (n+1) and Tenant Admin (n+2), which are placed automatically. */
	public record LevelDto(int level, String name, boolean reserved, List<String> designations) {
	}

	/** The designations of one level, offered when adding or editing an employee. */
	public record EligibleGroup(int level, String name, List<String> designations) {
	}

	/** Designations that can be given to an employee (highest level first), and how many are not in the hierarchy. */
	public record Eligible(List<EligibleGroup> groups, int unusedCount) {
	}

}
