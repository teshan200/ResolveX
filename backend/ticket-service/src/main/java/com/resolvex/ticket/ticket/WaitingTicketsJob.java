package com.resolvex.ticket.ticket;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Finishes what could not be done at once: an employee for the tickets that have none, for example because everyone
 * was on a break, and deadlines for the ones that got an employee while sla-service was down.
 */
@Configuration
@EnableScheduling
class WaitingTicketsJob {

	private final TicketAssignmentService assignment;

	private final SlaDeadlineService deadlines;

	WaitingTicketsJob(TicketAssignmentService assignment, SlaDeadlineService deadlines) {
		this.assignment = assignment;
		this.deadlines = deadlines;
	}

	@Scheduled(fixedDelayString = "${resolvex.assignment.retry-every}",
			initialDelayString = "${resolvex.assignment.retry-every}")
	void run() {
		this.assignment.assignWaiting();
		this.deadlines.startMissing();
	}

}
