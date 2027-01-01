package com.resolvex.ticket.ticket;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Looks again for an employee for the tickets that have none, for example because everyone was on a break. */
@Configuration
@EnableScheduling
class WaitingTicketsJob {

	private final TicketAssignmentService assignment;

	WaitingTicketsJob(TicketAssignmentService assignment) {
		this.assignment = assignment;
	}

	@Scheduled(fixedDelayString = "${resolvex.assignment.retry-every}",
			initialDelayString = "${resolvex.assignment.retry-every}")
	void run() {
		this.assignment.assignWaiting();
	}

}
