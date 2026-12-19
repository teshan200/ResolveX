package com.resolvex.org.branch;

import java.time.Instant;
import java.util.List;

/** What the web app receives. Field names match the web app. */
final class BranchResponses {

	private BranchResponses() {
	}

	/** A branch. {@code managerId} is null while it is Unassigned. */
	record BranchView(String id, String name, String address, String phone, String email, String managerId,
			int staffCount, String status) {
	}

	/** A branch as a row of the list. {@code manager} is the manager's employee record, or null. */
	record BranchRow(String id, String name, String address, String phone, String email, String managerId,
			int staffCount, String status, Object manager) {
	}

	record Counts(long all, long active, long inactive, long noManager) {
	}

	record BranchList(List<BranchRow> items, long total, int pageCount, Counts counts) {
	}

	/**
	 * Extra figures on the branch screen. QR codes, open complaints and the SLA breach rate belong to other services
	 * that do not exist yet, so they are zero or null for now.
	 */
	record Detail(Instant createdAt, Instant managerSince, int qrCodes, int openComplaints, String slaBreachRate) {
	}

	record BranchDetail(BranchView branch, Object manager, Detail detail) {
	}

}
