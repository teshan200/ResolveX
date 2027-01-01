package com.resolvex.ticket.ticket;

import java.time.Instant;
import java.util.List;

/** What the mobile app gets about an employee's tickets. Nothing here says who the customer is. */
final class MyTickets {

	private MyTickets() {
	}

	/** How a ticket stands for the employee who asks. ESCALATED means it has moved on to someone else. */
	enum Status {

		ASSIGNED, CLAIMED, IN_PROGRESS, ESCALATED, RESOLVED

	}

	record TicketList(List<Summary> tickets) {
	}

	/**
	 * One ticket in a list.
	 *
	 * @param title the start of what the customer wrote; null when they sent only a photo
	 * @param assignedAt when this employee got it
	 * @param claimedAt when this employee claimed it, or null
	 * @param claimDueAt when they must have claimed it; null, like the next two, until the company's policy is known
	 * @param resolveDueAt when they must have resolved it
	 * @param warnAtPercent how much of the time may pass before the app warns
	 */
	record Summary(String trackingCode, String title, Priority priority, Status status, String branchName,
			String servicePoint, Instant submittedAt, Instant assignedAt, Instant claimedAt, Instant claimDueAt,
			Instant resolveDueAt, Integer warnAtPercent) {
	}

	/**
	 * One ticket opened.
	 *
	 * @param confidence how sure the model was, from 0 to 1, or null when none was asked
	 * @param escalatedTo who got it after this employee, or null
	 * @param history newest first
	 */
	record Detail(Summary ticket, String description, Double confidence, String designation, EscalatedTo escalatedTo,
			List<HistoryLine> history) {
	}

	/** {@code name} is null while nobody there can take it. */
	record EscalatedTo(String name, String designation, Instant at) {
	}

	/** {@code actor} is null when the system did it. {@code byMe} is true for what the caller did. */
	record HistoryLine(long id, EventKind kind, String actor, boolean byMe, String note, Instant at) {
	}

}
