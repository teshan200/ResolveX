package com.resolvex.ticket.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.ticket.common.ApiException;

/** Opens the ticket of a complaint with the designation triage chose, then looks for the employee. */
@Service
public class TicketCreationService {

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final TicketAssignmentService assignment;

	private final TransactionTemplate transaction;

	private final Clock clock;

	public TicketCreationService(TicketRepository tickets, TicketAssignmentRepository assignments,
			TicketEventRepository events, TicketAssignmentService assignment,
			PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.assignment = assignment;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/** Returns false when the complaint already has its ticket, which is then left as it is. */
	public boolean create(UUID tenantId, NewTicketBody body) {
		if (alreadyExists(tenantId, body.trackingCode())) {
			return false;
		}
		try {
			this.transaction.executeWithoutResult((status) -> save(tenantId, body));
		}
		catch (DataIntegrityViolationException ex) {
			// The same complaint was sent twice at the same moment and the other one was first.
			if (alreadyExists(tenantId, body.trackingCode())) {
				return false;
			}
			throw ex;
		}
		this.assignment.assign(body.trackingCode(), tenantId);
		return true;
	}

	private boolean alreadyExists(UUID tenantId, String trackingCode) {
		return this.tickets.findById(trackingCode).map((ticket) -> {
			if (!ticket.getTenantId().equals(tenantId)) {
				throw ApiException.conflict("This tracking code is already used", "trackingCode");
			}
			return true;
		}).orElse(false);
	}

	/** The ticket, its first assignment and the first line of its history are saved together or not at all. */
	private void save(UUID tenantId, NewTicketBody body) {
		Instant now = this.clock.instant();
		Ticket ticket = this.tickets.saveAndFlush(new Ticket(body.trackingCode(), tenantId,
				new Ticket.Place(body.branchId(), body.branchName(), body.servicePoint()), body.description(),
				body.priority(), new Ticket.Findings(body.accusedDesignation(), body.againstBranchManager(),
						body.needsReview(), body.confidence()),
				body.submittedAt(), now));
		TicketAssignment first = new TicketAssignment(UUID.randomUUID(), ticket, body.designation(), body.level(),
				null, null, now);
		if (!TicketAssignmentService.TENANT_ADMIN.equalsIgnoreCase(body.designation())) {
			// Should this service stop right after saving, the background job still finds someone.
			first.tryAt(now.plus(TicketAssignmentService.TRY_AGAIN_AFTER));
		}
		this.assignments.save(first);
		this.events.save(TicketEvent.bySystem(ticket, EventKind.CREATED, null, now));
	}

}
