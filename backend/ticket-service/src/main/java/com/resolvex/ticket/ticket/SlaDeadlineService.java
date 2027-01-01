package com.resolvex.ticket.ticket;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.ticket.sla.SlaPolicy;
import com.resolvex.ticket.sla.SlaServiceClient;

/**
 * Sets the deadlines of an assignment from the company's SLA policy. Both count from the moment the employee got the
 * ticket, also when sla-service answers only later.
 */
@Service
class SlaDeadlineService {

	private static final Logger log = LoggerFactory.getLogger(SlaDeadlineService.class);

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final SlaEventRepository slaEvents;

	private final SlaServiceClient sla;

	private final TransactionTemplate transaction;

	private final Clock clock;

	SlaDeadlineService(TicketRepository tickets, TicketAssignmentRepository assignments, SlaEventRepository slaEvents,
			SlaServiceClient sla, PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.slaEvents = slaEvents;
		this.sla = sla;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** Called after the ticket was given to someone. Never fails the caller: a later try sets the deadlines. */
	void start(String trackingCode, UUID tenantId) {
		try {
			Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId).orElseThrow();
			// sla-service is asked outside a transaction, so no database connection is held while waiting.
			SlaPolicy policy = this.sla.policy(tenantId, ticket.getPriority().name());
			this.transaction.executeWithoutResult((status) -> set(trackingCode, tenantId, policy));
		}
		catch (RuntimeException ex) {
			log.warn("Could not set the deadlines of ticket {}: {}", trackingCode, ex.getMessage());
		}
	}

	/** Tries again for the tickets that have an employee but no deadlines yet. */
	void startMissing() {
		this.assignments.findTop50ByEmployeeIdIsNotNullAndEndedAtIsNullAndClaimDueAtIsNullOrderByAssignedAt()
			.forEach((assignment) -> start(assignment.getTrackingCode(), assignment.getTenantId()));
	}

	private void set(String trackingCode, UUID tenantId, SlaPolicy policy) {
		this.tickets.lock(trackingCode, tenantId).orElseThrow();
		this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(trackingCode, tenantId)
			.filter((current) -> current.getEmployeeId() != null && current.getClaimDueAt() == null)
			.ifPresent((current) -> {
				Instant start = current.getAssignedAt();
				current.dueBy(start.plus(Duration.ofMinutes(policy.acknowledgeMinutes())),
						start.plus(Duration.ofMinutes(policy.resolveMinutes())), policy.warnAtPercent());
				this.assignments.save(current);
				tell(current, SlaEvent.Kind.ASSIGNED);
				if (current.getClaimedAt() != null) {
					tell(current, SlaEvent.Kind.CLAIMED);
				}
			});
	}

	/** Called in the transaction that claims a ticket. */
	void claimed(TicketAssignment assignment) {
		tellIfStarted(assignment, SlaEvent.Kind.CLAIMED);
	}

	/** Called in the transaction that resolves or escalates a ticket. */
	void ended(TicketAssignment assignment) {
		tellIfStarted(assignment, SlaEvent.Kind.ENDED);
	}

	/** Without deadlines the workflow never heard of the assignment, and has no timer to stop. */
	private void tellIfStarted(TicketAssignment assignment, SlaEvent.Kind kind) {
		if (assignment.getClaimDueAt() != null) {
			tell(assignment, kind);
		}
	}

	private void tell(TicketAssignment assignment, SlaEvent.Kind kind) {
		this.slaEvents.save(new SlaEvent(assignment, kind, this.clock.instant()));
	}

}
