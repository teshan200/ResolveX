package com.resolvex.org.employee;

/** What the web app sends. All rules are checked in {@link EmployeeService}, not here. */
final class EmployeeRequests {

	private EmployeeRequests() {
	}

	/**
	 * Add an employee. {@code designation} is a name from the hierarchy. {@code branchManager} adds them as the Branch
	 * Manager of the branch instead (no designation). {@code status} is "Active" or "Inactive", default "Active".
	 */
	record Create(String name, String email, String designation, String branchId, String status,
			Boolean branchManager) {
	}

	/**
	 * Edit an employee. Anything left out (null) stays as it is. A {@code designation} of "Branch Manager" makes them
	 * the manager of the branch; if it already has one, {@code replaceManager} must be true and
	 * {@code previousManagerDesignation} says what the replaced manager becomes.
	 */
	record Update(String name, String email, String designation, String branchId, String status,
			Boolean replaceManager, String previousManagerDesignation) {
	}

}
