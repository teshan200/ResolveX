package com.resolvex.org.branch;

/** What the web app sends. All rules are checked in {@link BranchService}, not here. */
final class BranchRequests {

	private BranchRequests() {
	}

	/** Add a branch. {@code status} is "Active" or "Inactive" and defaults to "Active". */
	record Create(String name, String address, String phone, String email, String status) {
	}

	/** Edit a branch. Anything left out (null) stays as it is. */
	record Update(String name, String address, String phone, String email, String status) {
	}

}
