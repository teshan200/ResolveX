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

import com.resolvex.ticket.org.Person;

/**
 * Gives a ticket that has a role but no employee to the least busy person of that role who is not on a break. When
 * the whole role is away, it goes to the nearest level above with someone available. When nobody is, or org-service
 * does not answer, the ticket waits and is tried again.
 */
@Service
public class TicketAssignmentService {

	/** Complaints about the Branch Manager carry this role. They are never given to an employee. */
	static final String TENANT_ADMIN = "Tenant Admin";

	static final Duration TRY_AGAIN_AFTER = Duration.ofMinutes(1);

	private static final Logger log = LoggerFactory.getLogger(TicketAssignmentService.class);

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final CandidateFinder finder;

	private final EmployeeChooser chooser;

	private final SlaDeadlineService deadlines;

	private final TransactionTemplate transaction;

	private final Clock clock;

	TicketAssignmentService(TicketRepository tickets, TicketAssignmentRepository assignments,
			TicketEventRepository events, CandidateFinder finder, EmployeeChooser chooser,
			SlaDeadlineService deadlines, PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.finder = finder;
		this.chooser = chooser;
		this.deadlines = deadlines;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** Never fails the caller: the ticket is already saved, and a later try can still find someone. */
	public void assign(String trackingCode, UUID tenantId) {
		try {
			TicketAssignment waiting = waiting(trackingCode, tenantId);
			if (waiting == null) {
				return;
			}
			Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId).orElseThrow();
			// Other services are asked outside a transaction, so no database connection is held while waiting.
			Candidates candidates = find(ticket, waiting);
			if (candidates == null) {
				tryLater(trackingCode, tenantId);
				return;
			}
			this.transaction
				.executeWithoutResult((status) -> give(trackingCode, tenantId, ticket.getBranchId(), candidates));
			this.deadlines.start(trackingCode, tenantId);
		}
		catch (RuntimeException ex) {
			log.warn("Could not assign ticket {}: {}", trackingCode, ex.getMessage());
			tryLater(trackingCode, tenantId);
		}
	}

	/** Tries again the tickets whose turn has come. */
	public void assignWaiting() {
		this.assignments.findTop50ByNextTryAtLessThanEqualOrderByNextTryAt(this.clock.instant())
			.forEach((waiting) -> assign(waiting.getTrackingCode(), waiting.getTenantId()));
	}

	/** Null when an employee already has the ticket, or none should. */
	private TicketAssignment waiting(String trackingCode, UUID tenantId) {
		return this.assignments.findByTrackingCodeAndTenantIdAndEndedAtIsNull(trackingCode, tenantId)
			.filter((open) -> open.getEmployeeId() == null && open.getNextTryAt() != null)
			.orElse(null);
	}

	private Candidates find(Ticket ticket, TicketAssignment waiting) {
		Candidates sameRole = this.finder.inRole(ticket, waiting.getDesignation(), waiting.getLevel());
		return (sameRole != null) ? sameRole
				: this.finder.above(ticket, waiting.getDesignation(), waiting.getLevel()).candidates();
	}

	private void give(String trackingCode, UUID tenantId, UUID branchId, Candidates candidates) {
		this.chooser.waitForTurn(branchId);
		TicketAssignment waiting = waiting(trackingCode, tenantId);
		if (waiting == null) {
			return;
		}
		Person chosen = this.chooser.choose(tenantId, candidates);
		String designation = candidates.designationOf(chosen);
		Instant now = this.clock.instant();
		waiting.giveTo(chosen.id(), chosen.name(), designation, candidates.level(), now);
		this.assignments.save(waiting);
		Ticket ticket = this.tickets.findByTrackingCodeAndTenantId(trackingCode, tenantId).orElseThrow();
		this.events.save(
				TicketEvent.bySystem(ticket, EventKind.ASSIGNED, chosen.name() + " (" + designation + ")", now));
	}

	private void tryLater(String trackingCode, UUID tenantId) {
		try {
			this.assignments.postpone(trackingCode, tenantId, this.clock.instant().plus(TRY_AGAIN_AFTER));
		}
		catch (RuntimeException ex) {
			log.warn("Could not postpone ticket {}", trackingCode);
		}
	}

}
