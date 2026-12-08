package com.resolvex.org.employee;

import java.time.Instant;
import java.util.List;

/** What the web app receives. Field names match the web app. */
public final class EmployeeResponses {

	private EmployeeResponses() {
	}

	/**
	 * An employee. {@code level} is null when the designation is not in the hierarchy. {@code shift} is "In Shift" for
	 * an active employee and null otherwise: breaks are not tracked yet. {@code lastActiveAt} is null until the person
	 * has been seen, and then the web app shows "Invited" from {@code createdAt}.
	 */
	public record EmployeeView(String id, String name, String initials, String email, String designation,
			String branchId, String branchName, String status, Integer level, Instant lastActiveAt,
			Instant createdAt, int openTickets, String shift, String returnAt) {
	}

	public record Counts(long all, long active, long inactive) {
	}

	public record EmployeeList(List<EmployeeView> items, long total, int pageCount, Counts counts,
			List<EmployeeView> needsDesignation) {
	}

	public record Profile(EmployeeView employee, String slaMet, List<Object> complaints) {
	}

	public record BranchOption(String id, String name, String managerId, String managerName) {
	}

}
