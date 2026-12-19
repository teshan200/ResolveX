package com.resolvex.org.hierarchy;

import java.util.List;

/**
 * What a company starts with: the standard restaurant designations, laid out on three levels. The administrator
 * can rearrange all of it on Configure hierarchy. Branch Manager and Tenant Admin are not listed: they are
 * placed above the ordinary levels automatically.
 */
final class HierarchyDefaults {

	static final String BRANCH_MANAGER = "Branch Manager";

	static final String TENANT_ADMIN = "Tenant Admin";

	record Level(int number, String name, List<String> designations) {
	}

	static final List<Level> LEVELS = List.of(
			new Level(1, "Team Members",
					List.of("Waiter / Waitress", "Busser / Table Cleaner", "Cashier / POS Operator",
							"Cleaner / Housekeeper", "Delivery Rider / Driver", "General Chef / Line Cook")),
			new Level(2, "Team Leads",
					List.of("Head Waiter", "Head Chef / Kitchen Manager", "Cleaning Supervisor", "Delivery Supervisor")),
			new Level(3, "Supervisors", List.of("Floor Supervisor")));

	/** Defined but not placed on any level. */
	static final List<String> UNUSED = List.of("Host / Hostess", "Bartender", "Barista", "Security Guard",
			"Bar Supervisor", "Assistant Branch Manager", "Security Supervisor / Chief Security Officer");

	private HierarchyDefaults() {
	}

}
