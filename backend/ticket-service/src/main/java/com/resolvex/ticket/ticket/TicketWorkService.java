package com.resolvex.ticket.ticket;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.resolvex.ticket.common.ApiException;
import com.resolvex.ticket.org.OrgServiceClient;
import com.resolvex.ticket.org.Person;

/**
 * What an employee does with a ticket they have: claim it, tell how it is going, resolve it or pass it up. Claiming,
 * resolving or escalating twice is the same as once, so the app can safely send it again after a lost connection.
 */
@Service
class TicketWorkService {

	private static final String CLAIM_FIRST = "Claim this ticket first";

	private final TicketRepository tickets;

	private final TicketAssignmentRepository assignments;

	private final TicketEventRepository events;

	private final MyTicketsService myTickets;

	private final TicketEscalationService escalation;

	private final SlaDeadlineService deadlines;

	private final OrgServiceClient org;

	private final TransactionTemplate transaction;

	private final Clock clock;

	TicketWorkService(TicketRepository tickets, TicketAssignmentRepository assignments, TicketEventRepository events,
			MyTicketsService myTickets, TicketEscalationService escalation, SlaDeadlineService deadlines,
			OrgServiceClient org, PlatformTransactionManager transactionManager, Clock clock) {
		this.tickets = tickets;
		this.assignments = assignments;
		this.events = events;
		this.myTickets = myTickets;
		this.escalation = escalation;
		this.deadlines = deadlines;
		this.org = org;
		this.transaction = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	MyTickets.Detail claim(UUID tenantId, String accessToken, String trackingCode) {
		Person me = this.org.me(accessToken);
		return change(tenantId, me, trackingCode, (ticket, mine) -> {
			mustStillHave(mine);
			if (ticket.getStatus() != TicketStatus.ASSIGNED) {
				return;
			}
			Instant now = this.clock.instant();
			ticket.moveTo(TicketStatus.CLAIMED);
			mine.claim(now);
			this.deadlines.claimed(mine);
			record(ticket, me, EventKind.CLAIMED, null, now);
		});
	}

	MyTickets.Detail progress(UUID tenantId, String accessToken, String trackingCode,
			MyTicketRequests.Progress progress) {
		Person me = this.org.me(accessToken);
		TicketStatus status = TicketStatus.valueOf(progress.status().name());
		String note = (progress.note() != null && !progress.note().isBlank()) ? progress.note().strip() : null;
		return change(tenantId, me, trackingCode, (ticket, mine) -> {
			mustStillHave(mine);
			mustBeClaimed(ticket);
			if (note == null && ticket.getStatus() == status) {
				throw ApiException.badRequest("Nothing to update", Map.of("note", "Add a note or change the status"));
			}
			ticket.moveTo(status);
			record(ticket, me, EventKind.PROGRESS, note, this.clock.instant());
		});
	}

	MyTickets.Detail resolve(UUID tenantId, String accessToken, String trackingCode,
			MyTicketRequests.Resolution resolution) {
		Person me = this.org.me(accessToken);
		return change(tenantId, me, trackingCode, (ticket, mine) -> {
			if (mine.getEndReason() == EndReason.RESOLVED) {
				return;
			}
			mustStillHave(mine);
			mustBeClaimed(ticket);
			Instant now = this.clock.instant();
			ticket.resolve(now);
			mine.end(EndReason.RESOLVED, now);
			this.deadlines.ended(mine);
			record(ticket, me, EventKind.RESOLVED, resolution.note().strip(), now);
		});
	}

	/** They cannot resolve it, so it goes to someone at the next level. */
	MyTickets.Detail escalate(UUID tenantId, String accessToken, String trackingCode,
			MyTicketRequests.Escalation request) {
		Person me = this.org.me(accessToken);
		TicketAssignment mine = mine(tenantId, me, trackingCode);
		if (mine.getEndReason() != EndReason.ESCALATED) {
			mustStillHave(mine);
			if (mine.getClaimedAt() == null) {
				throw conflict(CLAIM_FIRST);
			}
			String note = request.reason().strip() + ": " + request.note().strip();
			switch (this.escalation.handOver(tenantId, trackingCode, mine.getId(), me, note).outcome()) {
				case NOBODY_AVAILABLE ->
					throw conflict("Nobody at a higher level is available right now. Try again in a few minutes.");
				case AT_THE_TOP -> throw conflict("There is no higher level to escalate to");
				case NOT_NEEDED -> {
					// It changed at the same moment. Moved on by its deadline is fine too; resolved is not.
					if (mine(tenantId, me, trackingCode).getEndReason() != EndReason.ESCALATED) {
						throw conflict("This ticket is already resolved");
					}
				}
				case ESCALATED -> {
				}
			}
		}
		return this.myTickets.detail(tenantId, me.id(), trackingCode);
	}

	/**
	 * Makes one change to a ticket and answers how it stands afterwards. The ticket is locked first, so a claim and
	 * an escalation at the same moment happen one after the other and the second one sees what the first one did.
	 */
	private MyTickets.Detail change(UUID tenantId, Person me, String trackingCode,
			BiConsumer<Ticket, TicketAssignment> change) {
		return this.transaction.execute((status) -> {
			Ticket ticket = this.tickets.lock(trackingCode, tenantId).orElseThrow(TicketWorkService::notFound);
			change.accept(ticket, mine(tenantId, me, trackingCode));
			return this.myTickets.detail(tenantId, me.id(), trackingCode);
		});
	}

	/** The last time they had the ticket. 404 when they never did. */
	private TicketAssignment mine(UUID tenantId, Person me, String trackingCode) {
		List<TicketAssignment> mine = this.assignments
			.findByTrackingCodeAndTenantIdOrderByAssignedAt(trackingCode, tenantId)
			.stream()
			.filter((assignment) -> me.id().equals(assignment.getEmployeeId()))
			.toList();
		if (mine.isEmpty()) {
			throw notFound();
		}
		return mine.getLast();
	}

	private void record(Ticket ticket, Person me, EventKind kind, String note, Instant now) {
		this.events.save(TicketEvent.by(me.id(), me.name(), ticket, kind, note, now));
	}

	private static void mustStillHave(TicketAssignment mine) {
		if (mine.getEndReason() == EndReason.ESCALATED) {
			throw conflict("This ticket has been escalated to someone else");
		}
		if (mine.getEndReason() == EndReason.RESOLVED) {
			throw conflict("This ticket is already resolved");
		}
	}

	private static void mustBeClaimed(Ticket ticket) {
		if (ticket.getStatus() == TicketStatus.ASSIGNED) {
			throw conflict(CLAIM_FIRST);
		}
	}

	private static ApiException conflict(String message) {
		return ApiException.of(409, message, Map.of());
	}

	private static ApiException notFound() {
		return ApiException.notFound("Ticket not found");
	}

}
